package btm.m.auraplayer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.playback.LyricTheme
import btm.m.auraplayer.playback.NowPlayingConfig
import btm.m.auraplayer.playback.lyricScaleMultiplier
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class LyricPreviewLine(val main: String, val sub: String)

private val PreviewLines = listOf(
    LyricPreviewLine("风把晚霞吹成了海", "The wind blows the sunset into the sea"),
    LyricPreviewLine("我们沿着星光慢慢走", "We walk slowly along the starlight"),
    LyricPreviewLine("这一刻时间为我们停留", "This moment, time stops for us"),
    LyricPreviewLine("把未说出口的话留给明天", "Leave the unspoken words for tomorrow"),
    LyricPreviewLine("直到晨光落在肩上", "Until the morning light falls on our shoulders"),
)

private data class PreviewPalette(val top: Color, val bottom: Color, val accent: Color)

private fun lyricPreviewPalette(theme: LyricTheme, dark: Boolean): PreviewPalette = when (theme) {
    LyricTheme.BLUR -> PreviewPalette(Color(0xFF0A1628), Color(0xFF142C47), Color(0xFF9DD5FF))
    LyricTheme.TOKYO_CITYSCAPE -> PreviewPalette(Color(0xFF2A1730), Color(0xFF4B2435), Color(0xFFFFD39A))
    else -> if (dark) PreviewPalette(Color(0xFF151922), Color(0xFF242B3A), Color(0xFFB9D8FF))
    else PreviewPalette(Color(0xFFEAF1FA), Color(0xFFD7E4F5), Color(0xFF2B5F9E))
}

/**
 * 歌词样式设置页实时预览卡：主题、主歌词缩放、翻译/发音缩放变化时即时反映在预览中。
 * 当前行每隔约 2.6 秒自动向下推进一行，用来观察切句强调、非当前行模糊与副行跟随。
 */
@Composable
internal fun LyricStylePreviewCard(
    config: NowPlayingConfig,
    modifier: Modifier = Modifier,
) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val palette = lyricPreviewPalette(config.lyricTheme, dark)
    val reduceMotion = LocalReduceMotion.current || AuraMotion.reduced
    var focusIndex by remember { mutableIntStateOf(2) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            focusIndex = 2
            return@LaunchedEffect
        }
        while (true) {
            delay(2600)
            focusIndex = if (focusIndex >= 3) 1 else focusIndex + 1
        }
    }
    val mainScaleTarget = lyricScaleMultiplier(config.mainLyricScalePercent).coerceIn(.72f, 1.32f)
    val subScaleTarget = lyricScaleMultiplier(config.bgLyricScalePercent).coerceIn(.72f, 1.32f)
    val mainScale by animateFloatAsState(
        mainScaleTarget,
        spring(dampingRatio = .97f, stiffness = 247f),
        label = "lyricPreviewMainScale",
    )
    val subScale by animateFloatAsState(
        subScaleTarget,
        spring(dampingRatio = .97f, stiffness = 247f),
        label = "lyricPreviewSubScale",
    )
    val accent by animateColorAsState(palette.accent, label = "lyricPreviewAccent")
    val cardShape = RoundedCornerShape(24.dp)

    Column(
        modifier
            .fillMaxWidth()
            .height(204.dp)
            .clip(cardShape)
            .background(Brush.verticalGradient(listOf(palette.top, palette.bottom)))
            .border(.8.dp, Color.White.copy(alpha = if (dark) .14f else .38f), cardShape)
            .padding(horizontal = 20.dp, vertical = 13.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("lyric_live_preview", "实时预览"),
                color = Color.White.copy(alpha = .88f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                tr("lyric_live_preview_hint", "主歌词 %d%% · 副行 %d%%").format(
                    config.mainLyricScalePercent.toInt(),
                    config.bgLyricScalePercent.toInt(),
                ),
                color = Color.White.copy(alpha = .56f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PreviewLines.forEachIndexed { index, line ->
                val focused = index == focusIndex
                val near = kotlin.math.abs(index - focusIndex) <= 1
                val alpha by animateFloatAsState(
                    when {
                        focused -> 1f
                        near -> .46f
                        else -> .20f
                    },
                    spring(dampingRatio = .97f, stiffness = 247f),
                    label = "lyricPreviewAlpha$index",
                )
                val scale by animateFloatAsState(
                    if (focused) 1f else .94f,
                    spring(dampingRatio = .97f, stiffness = 247f),
                    label = "lyricPreviewLineScale$index",
                )
                val blurRadius by animateFloatAsState(
                    if (focused || !near) 0f else 1.1f,
                    spring(dampingRatio = .97f, stiffness = 247f),
                    label = "lyricPreviewBlur$index",
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (focused) 4.dp else 1.5.dp)
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = scale * if (focused) mainScale else 1f
                            scaleY = scale * if (focused) mainScale else 1f
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .5f)
                        }
                        .then(if (blurRadius > .05f) Modifier.blur(blurRadius.dp) else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        line.main,
                        color = if (focused) Color.White else Color.White.copy(alpha = .84f),
                        fontSize = if (focused) 17.sp else 13.5.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (focused) {
                        Text(
                            line.sub,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .graphicsLayer {
                                    scaleX = subScale
                                    scaleY = subScale
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .5f)
                                },
                            color = accent.copy(alpha = .86f),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}