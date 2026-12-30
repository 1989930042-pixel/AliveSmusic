// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import btm.m.auraplayer.ui.navigation.NavigationStyle
import btm.m.auraplayer.ui.navigation.alive.aliveSurface
import btm.m.auraplayer.ui.navigation.alive.rememberAliveMaterial
import btm.m.auraplayer.ui.player.PlayerNavigationGeometry
import com.kyant.backdrop.Backdrop as KyantBackdrop
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LocateButtonSize = 44.dp
private val LocateAccent = Color(0xFF0071E3)
internal val CollectionLocateFlashColor = Color(0xFF8E8E93)
private val LocateLightSurface = Color(0xFFF6F6F9).copy(alpha = .88f)

/**
 * 歌单详情悬浮定位按钮的跨层控制器：页面只更新可见性/点击行为，
 * 按钮本身挂在根壳层采样实时页面 backdrop，避免在歌单录制层内自引用。
 */
internal class CollectionLocateController {
    var visible by mutableStateOf(false)
        private set
    var onClick: (() -> Unit)? by mutableStateOf(null)
        private set
    private var owner: Any? = null

    fun update(owner: Any, visible: Boolean, onClick: (() -> Unit)?) {
        if (visible) {
            this.owner = owner
            if (this.visible != true) this.visible = true
            if (this.onClick !== onClick) this.onClick = onClick
        } else if (this.owner === owner) {
            this.owner = null
            this.visible = false
            this.onClick = null
        }
    }

    fun clear(owner: Any) {
        if (this.owner === owner) {
            this.owner = null
            this.visible = false
            this.onClick = null
        }
    }
}

internal val LocalCollectionLocateController = compositionLocalOf<CollectionLocateController?> { null }

/** 歌单详情页悬浮定位按钮：固定在底部搜索按钮正上方，浅色 Alive 玻璃圆钮。 */
@Composable
internal fun CollectionLocateOverlay(
    controller: CollectionLocateController,
    navigationStyle: String,
    navigationOffset: Dp,
    backdrop: KyantBackdrop,
    miuixBackdrop: MiuixBackdrop?,
    modifier: Modifier = Modifier,
) {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = navInset + PlayerNavigationGeometry.bottomSpacing + PlayerNavigationGeometry.barHeight +
        navigationOffset.coerceAtLeast(0.dp) + 12.dp
    AnimatedVisibility(
        visible = controller.visible && controller.onClick != null,
        modifier = modifier.padding(end = PlayerNavigationGeometry.outerInset, bottom = bottom),
        enter = fadeIn(AuraMotion.scaledTween(180)) + scaleIn(
            animationSpec = AuraMotion.scaledTween(220),
            initialScale = .86f,
        ),
        exit = fadeOut(AuraMotion.scaledTween(140)) + scaleOut(
            animationSpec = AuraMotion.scaledTween(160),
            targetScale = .86f,
        ),
    ) {
        val action = controller.onClick ?: {}
        CollectionLocateButton(
            navigationStyle = navigationStyle,
            backdrop = backdrop,
            miuixBackdrop = miuixBackdrop,
            onClick = action,
        )
    }
}

@Composable
private fun CollectionLocateButton(
    navigationStyle: String,
    backdrop: KyantBackdrop,
    miuixBackdrop: MiuixBackdrop?,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale = rememberPressBounce(interaction, enabled = true)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(pressed) {
        if (pressed) haptics.performAuraConfirm()
    }
    val shape = CircleShape
    val advanced = LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported()
    val aliveMaterial = rememberAliveMaterial()
    val surfaceModifier = when {
        navigationStyle == NavigationStyle.SMOOTH.preferenceValue || usesSolidGlass() || !advanced -> {
            Modifier.background(LocateLightSurface, shape)
        }
        usesAliveGlass() && !LocalSeamlessLiteChrome.current -> {
            // 统一 Alive 材质：直接使用全局 AliveMaterial 参数，并与页面背景实时采样融合。
            Modifier.aliveSurface(
                backdrop = backdrop,
                shape = shape,
                radius = { size -> minOf(size.width, size.height) / 2f },
                dark = false,
                accent = MiuixTheme.colorScheme.primary,
                material = aliveMaterial,
                fallback = LocateLightSurface,
            )
        }
        else -> statusCapsuleMaterial(
            navigationStyle = navigationStyle,
            shape = shape,
            fallbackBackground = LocateLightSurface,
            dark = false,
            aliveMaterial = true,
            backdrop = backdrop,
            miuixBackdrop = miuixBackdrop,
        )
    }
    Box(
        modifier = Modifier
            .size(LocateButtonSize)
            .pressBounce(pressScale)
            .shadow(
                elevation = 2.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = .12f),
                spotColor = Color.Black.copy(alpha = .16f),
            )
            .then(surfaceModifier)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = tr("locate_current_song", "定位当前播放") },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val stroke = 1.8.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringRadius = size.minDimension * .30f
            drawCircle(
                color = LocateAccent,
                radius = ringRadius,
                center = center,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawCircle(color = LocateAccent, radius = 2.dp.toPx(), center = center)
            val inner = ringRadius + 2.dp.toPx()
            val outer = size.minDimension / 2f - stroke / 2f
            val ticks = listOf(
                Offset(center.x, center.y - inner) to Offset(center.x, center.y - outer),
                Offset(center.x, center.y + inner) to Offset(center.x, center.y + outer),
                Offset(center.x - inner, center.y) to Offset(center.x - outer, center.y),
                Offset(center.x + inner, center.y) to Offset(center.x + outer, center.y),
            )
            ticks.forEach { (start, end) ->
                drawLine(
                    color = LocateAccent,
                    start = start,
                    end = end,
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** 歌单定位行 key 匹配：普通行 key 为歌曲 key，排行榜为 rank-<key>，多列行 songRows 为 row:k1|k2。 */
internal fun collectionLocateRowKeyMatches(itemKey: Any?, songKey: String): Boolean {
    val key = itemKey as? String ?: return false
    if (key == songKey || key == "rank-$songKey") return true
    if (key.startsWith("row:")) {
        return key.substring(5).split('|').any { it == songKey }
    }
    return false
}

internal fun collectionLocateRowColumns(
    columns: Int,
    listeningRank: Boolean,
    canReorder: Boolean,
    selectionMode: Boolean,
): Int = if (listeningRank || (canReorder && (selectionMode || columns == 1))) {
    1
} else {
    minOf(columns, 2).coerceAtLeast(1)
}

internal fun collectionLocateTargetItemIndex(
    trackIndex: Int,
    columns: Int,
    listeningRank: Boolean,
    canReorder: Boolean,
    selectionMode: Boolean,
    hasUploadProgress: Boolean,
): Int {
    if (trackIndex < 0) return -1
    val rowColumns = collectionLocateRowColumns(columns, listeningRank, canReorder, selectionMode)
    return 1 + (if (hasUploadProgress) 1 else 0) + trackIndex / rowColumns
}
