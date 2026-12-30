// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import btm.m.auraplayer.ui.AuraMotion
import btm.m.auraplayer.ui.LocalReduceMotion
import btm.m.auraplayer.ui.LocalStaticAod
import btm.m.auraplayer.ui.sharedBlurEffect

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.R
import btm.m.auraplayer.lyrics.LyricSize
import btm.m.auraplayer.lyrics.LyricsMatchSource
import btm.m.auraplayer.playback.LyricTranslationSource
import btm.m.auraplayer.ui.playerStatusCapsuleSurface
import btm.m.auraplayer.ui.rememberKyantBackdropFromMiuix
import btm.m.auraplayer.ui.tr
import androidx.compose.ui.platform.LocalDensity
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

internal fun lyricsMatchSourceLabel(source: LyricsMatchSource): String = when (source) {
    LyricsMatchSource.AUTO -> tr("lyrics_match_auto", "自动匹配（失败自动回退）")
    LyricsMatchSource.QQ -> tr("lyrics_source_qq", "QQ 音乐")
    LyricsMatchSource.NETEASE -> tr("lyrics_source_netease", "网易云音乐")
    LyricsMatchSource.KUGOU -> tr("lyrics_source_kugou", "酷狗音乐")
    LyricsMatchSource.KUWO -> tr("lyrics_source_kuwo", "酷我音乐")
    LyricsMatchSource.LRCLIB -> tr("lyrics_source_lrclib", "LrcLib")
}

internal fun lyricSizeLabel(size: LyricSize): String = when (size) {
    LyricSize.EXTRA_SMALL -> tr("lyrics_size_extra_small", "极小")
    LyricSize.SMALL -> tr("lyrics_size_small", "小")
    LyricSize.REGULAR -> tr("lyrics_size_regular", "常规")
    LyricSize.LARGE -> tr("lyrics_size_large", "大")
    LyricSize.EXTRA_LARGE -> tr("lyrics_size_extra_large", "极大")
}

/** A single glass surface expands from the button's anchored corner. */
@Composable
internal fun LyricOptionsMenu(
    model: AuraViewModel, backdrop: Backdrop, monetTint: Color,
    anchorX: Dp, anchorY: Dp, screenWidth: Dp, topInset: Dp,
    showLyricSize: Boolean,
    modifier: Modifier = Modifier,
    onExpandedChange: (Boolean) -> Unit = {},
    expandDownTo: Dp? = null,
    expandLeftTo: Dp = 0.dp,
    buttonSize: Dp = 44.dp,
) {
    var expanded by remember { mutableStateOf(false) }
    val static = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val progress = remember { Animatable(0f) }
    val tint by animateColorAsState(
        monetTint,
        if (static) snap() else AuraMotion.scaledTween(1000),
        label = "lyricMenuMonet",
    )
    LaunchedEffect(expanded, static) {
        onExpandedChange(expanded)
        progress.animateTo(
            if (expanded) 1f else 0f,
            if (static) snap() else spring(.88f, if (expanded) 360f else 430f, visibilityThreshold = .0005f),
        )
    }
    DisposableEffect(Unit) { onDispose { onExpandedChange(false) } }
    BackHandler(expanded) { expanded = false }
    val p = progress.value.coerceIn(0f, 1f)
    val isLight = tint.luminance() >= 0.5f
    val menuInk = if (isLight) Color(0xFF1A1A1E) else Color.White
    val expandDown = expandDownTo != null
    val availableWidth = if (expandDown) anchorX + buttonSize - expandLeftTo else screenWidth - anchorX - 16.dp
    val menuWidth = (minOf(260.dp, availableWidth) * .9f).coerceAtLeast(buttonSize)
    val baseMenuHeight = (if (showLyricSize) 348.dp else 92.dp) +
        (if (model.hasDualTranslationSources) 120.dp else 0.dp) +
        300.dp + // 歌词匹配来源（自动 + 5 个来源）
        98.dp + // 歌词偏移校准
        56.dp // AI 逐字歌词开关
    val availableHeight = if (expandDownTo != null) expandDownTo - anchorY else anchorY + buttonSize - topInset
    val menuHeight = minOf(baseMenuHeight, availableHeight.coerceAtLeast(buttonSize))
    val width = buttonSize + (menuWidth - buttonSize) * p
    val height = buttonSize + (menuHeight - buttonSize) * p
    val menuX = if (expandDown) anchorX + buttonSize - width else anchorX
    val menuY = if (expandDown) anchorY else anchorY + buttonSize - height
    val radius = 22.dp + 4.dp * p
    val shape = RoundedCornerShape(radius)
    val radiusPx = with(LocalDensity.current) { radius.toPx() }
    val kyantBackdrop = rememberKyantBackdropFromMiuix(backdrop)
    Box(Modifier.fillMaxSize().then(modifier)) {
        if (expanded || p > 0f) Box(Modifier.fillMaxSize()
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null) { expanded = false })
        Box(Modifier.offset(menuX, menuY).size(width, height)) {
            // Glass sits behind its content so the translate icon and option rows never get
            // covered by shader/material layers on some ROM glass implementations.
            Box(
                Modifier
                    .matchParentSize()
                    .then(
                        Modifier.playerStatusCapsuleSurface(
                            navigationStyle = model.settings.value.navigation,
                            shape = shape,
                            backdrop = kyantBackdrop,
                            miuixBackdrop = backdrop,
                            aliveRadius = { size -> radiusPx.coerceAtMost(minOf(size.width, size.height) / 2f) },
                        ),
                    )
                    .clip(shape),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null, enabled = !expanded, onClick = { expanded = true }),
                contentAlignment = Alignment.Center,
            ) {
            // Keep the menu measured at its final size while the enclosing glass changes shape.
            Box(Modifier.matchParentSize().clip(shape)) {
                if (p > 0f) Column(Modifier.width(menuWidth).heightIn(max = menuHeight)
                    .graphicsLayer {
                        alpha = ((p - .2f) / .8f).coerceIn(0f, 1f)
                        val blurPx = (1f - p) * 12f * density
                        if (!static && blurPx > .5f) {
                            clip = true
                            renderEffect = sharedBlurEffect(blurPx)
                        } else {
                            renderEffect = null
                        }
                    }
                    .verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 0.dp)) {
                    OptionRow(
                        if (model.showPronunciation) tr("hide_pronunciation", "隐藏发音") else tr("show_pronunciation", "显示发音"),
                        model.showPronunciation, enabled = expanded, inkColor = menuInk,
                    ) { model.lyricsOptions(model.showTranslation, !model.showPronunciation) }
                    OptionRow(
                        if (model.showTranslation) tr("hide_translation", "隐藏翻译") else tr("show_translation", "显示翻译"),
                        model.showTranslation, enabled = expanded, inkColor = menuInk,
                    ) { model.lyricsOptions(!model.showTranslation, model.showPronunciation) }
                    OptionRow(
                        if (model.aiWordLyrics) tr("ai_word_lyrics_on", "AI 逐字歌词：开") else tr("ai_word_lyrics_off", "AI 逐字歌词：关"),
                        model.aiWordLyrics, enabled = expanded, inkColor = menuInk,
                    ) { model.toggleAiWordLyrics(!model.aiWordLyrics) }
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth()
                        .height(1.dp).background(menuInk.copy(alpha = .16f)))
                    LyricOffsetCalibrationRow(
                        offsetMs = model.lyricOffsetMs,
                        enabled = expanded,
                        inkColor = menuInk,
                        onAdjust = model::adjustLyricOffset,
                        onReset = model::resetLyricOffset,
                    )
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth()
                        .height(1.dp).background(menuInk.copy(alpha = .16f)))
                    Text(tr("lyrics_match_source", "歌词匹配来源"), color = menuInk.copy(alpha = .65f), fontSize = 12.sp,
                        modifier = Modifier.padding(start = 18.dp, bottom = 4.dp))
                    LyricsMatchSource.entries.forEach { source ->
                        OptionRow(
                            lyricsMatchSourceLabel(source),
                            model.lyricsMatchSource == source,
                            enabled = expanded,
                            inkColor = menuInk,
                        ) { model.changeLyricsMatchSource(source) }
                    }
                    if (model.hasDualTranslationSources) {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth()
                            .height(1.dp).background(menuInk.copy(alpha = .16f)))
                        Text(tr("translation_source", "翻译来源"), color = menuInk.copy(alpha = .65f), fontSize = 12.sp,
                            modifier = Modifier.padding(start = 18.dp, bottom = 4.dp))
                        OptionRow(
                            tr("translation_source_llm", "大模型翻译"),
                            model.lyricTranslationSource == LyricTranslationSource.LLM,
                            enabled = expanded, inkColor = menuInk,
                        ) { model.changeLyricTranslationSource(LyricTranslationSource.LLM) }
                        OptionRow(
                            tr("translation_source_network", "网络检索"),
                            model.lyricTranslationSource == LyricTranslationSource.NETWORK,
                            enabled = expanded, inkColor = menuInk,
                        ) { model.changeLyricTranslationSource(LyricTranslationSource.NETWORK) }
                    }
                    if (showLyricSize) {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth()
                            .height(1.dp).background(menuInk.copy(alpha = .16f)))
                        Text(tr("lyrics_size", "歌词大小"), color = menuInk.copy(alpha = .65f), fontSize = 12.sp,
                            modifier = Modifier.padding(start = 18.dp, bottom = 4.dp))
                        LyricSize.entries.forEach { size ->
                            OptionRow(lyricSizeLabel(size), model.lyricSize == size, enabled = expanded, inkColor = menuInk) {
                                model.changeLyricSize(size)
                            }
                        }
                    }
                }
                val iconAlpha = (1f - p * 2f).coerceIn(0f, 1f)
                if (iconAlpha > 0f) Image(painterResource(R.drawable.ic_player_translate), tr("lyrics_options", "歌词选项"),
                    Modifier.align(if (expandDown) Alignment.TopEnd else Alignment.BottomStart)
                        .size(buttonSize).padding(if (expandDown) 6.dp else 10.dp)
                        .graphicsLayer {
                            alpha = iconAlpha
                            val blurPx = p * 16f * density
                            if (!static && blurPx > .5f) {
                                clip = true
                                renderEffect = sharedBlurEffect(blurPx)
                            } else {
                                renderEffect = null
                            }
                        },
                    colorFilter = ColorFilter.tint(menuInk))
            }
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, checked: Boolean, enabled: Boolean, inkColor: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp).clickable(enabled = enabled, onClick = onClick)
        .semantics { selected = checked }.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = inkColor, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f))
        if (checked) Image(painterResource(R.drawable.ic_player_check), null,
            Modifier.size(19.dp), colorFilter = ColorFilter.tint(inkColor))
    }
}


@Composable
private fun LyricOffsetCalibrationRow(
    offsetMs: Int,
    enabled: Boolean,
    inkColor: Color,
    onAdjust: (Int) -> Unit,
    onReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("lyrics_offset_calibration", "歌词偏移校准（+为延后）"),
                color = inkColor.copy(alpha = .72f),
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (offsetMs == 0) tr("lyrics_offset_off", "未偏移") else {
                    val sign = if (offsetMs > 0) "+" else "-"
                    val absMs = kotlin.math.abs(offsetMs)
                    String.format("%s%.1fs", sign, absMs / 1000f)
                },
                color = inkColor.copy(alpha = .9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OffsetStepButton("-0.1s", enabled, inkColor) { onAdjust(-100) }
            OffsetStepButton(tr("lyrics_offset_reset", "归零"), enabled, inkColor, Modifier.weight(1f), onReset)
            OffsetStepButton("+0.1s", enabled, inkColor) { onAdjust(100) }
        }
    }
}

@Composable
private fun OffsetStepButton(
    label: String,
    enabled: Boolean,
    inkColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(inkColor.copy(alpha = if (enabled) .10f else .04f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = inkColor.copy(alpha = if (enabled) .92f else .4f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
