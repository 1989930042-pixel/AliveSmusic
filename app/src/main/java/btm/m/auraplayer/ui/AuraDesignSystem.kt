// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 全局圆角、间距与字阶 token：新页面与共享组件统一从这里取值。 */
internal object AuraRadius {
    val Card = 22.5.dp
    val LargeCard = 26.dp
    val Sheet = 28.dp
    val Poster = 17.dp
    val Pill = 999.dp
}

internal object AuraSpacing {
    val CardPaddingH = 16.dp
    val CardPaddingV = 14.dp
    val CardGap = 12.dp
    val SectionGap = 18.dp
    val RowGap = 10.dp
}

internal object AuraType {
    val PageTitle = 17.sp
    val SectionTitle = 14.sp
    val CardTitle = 15.sp
    val Body = 13.sp
    val BodySmall = 12.sp
    val Caption = 11.sp
    val Micro = 9.5.sp
    val TitleWeight = FontWeight.SemiBold
    val StrongWeight = FontWeight.Bold
    val CapsWeight = FontWeight.Bold
}

/** 全局玻璃表面分档：把卡片/弹层/浮层的底色透明度与描边收敛到同一套规则。 */
internal enum class AuraGlassLevel(
    internal val fillDark: Float,
    internal val fillLight: Float,
    internal val strokeDark: Float,
    internal val strokeLight: Float,
) {
    Subtle(.42f, .64f, .06f, .18f),
    Card(.58f, .76f, .08f, .24f),
    Raised(.66f, .84f, .11f, .28f),
}

@Composable
internal fun isAuraDarkSurface(): Boolean = MiuixTheme.colorScheme.surface.luminance() < .5f

@Composable
internal fun auraGlassFill(
    level: AuraGlassLevel = AuraGlassLevel.Card,
    base: Color = MiuixTheme.colorScheme.surfaceContainer,
): Color = base.copy(alpha = if (isAuraDarkSurface()) level.fillDark else level.fillLight)

@Composable
internal fun auraGlassBorder(level: AuraGlassLevel = AuraGlassLevel.Card): Color =
    Color.White.copy(alpha = if (isAuraDarkSurface()) level.strokeDark else level.strokeLight)

@Composable
internal fun Modifier.auraGlassSurface(
    shape: Shape = RoundedCornerShape(AuraRadius.Card),
    level: AuraGlassLevel = AuraGlassLevel.Card,
    base: Color = MiuixTheme.colorScheme.surfaceContainer,
): Modifier {
    val fill = auraGlassFill(level, base)
    val top = fill.copy(alpha = (fill.alpha + .06f).coerceAtMost(1f))
    val bottom = fill.copy(alpha = (fill.alpha * .92f).coerceIn(0f, 1f))
    return this
        .clip(shape)
        .background(Brush.verticalGradient(0f to top, .52f to fill, 1f to bottom), shape)
        .border(.7.dp, auraGlassBorder(level), shape)
}

/** 共享玻璃卡片：统一圆角、表面 token 与可选一镜展开快照挂载。 */
@Composable
internal fun AuraGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AuraRadius.Card,
    level: AuraGlassLevel = AuraGlassLevel.Card,
    contentPadding: PaddingValues = PaddingValues(horizontal = AuraSpacing.CardPaddingH, vertical = AuraSpacing.CardPaddingV),
    fillHeight: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    SeamlessCard(
        modifier = modifier.fillMaxWidth().then(if (fillHeight) Modifier.fillMaxHeight() else Modifier).then(clickModifier),
        cornerRadius = cornerRadius,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = auraGlassFill(level)),
    ) {
        Column(
            Modifier.fillMaxWidth().then(if (fillHeight) Modifier.fillMaxHeight() else Modifier).padding(contentPadding),
            content = content,
        )
    }
}

/** 共享分区标题：与统计页/我的页等卡片的标题字阶、颜色、行高一致。 */
@Composable
internal fun AuraSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            fontSize = AuraType.SectionTitle,
            fontWeight = AuraType.TitleWeight,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/** 统一详情页内容内距：所有由 AppPage 提供的 padding 都追加同一套顶部偏移与页面边距。 */
internal fun auraPageContentPadding(
    padding: PaddingValues,
    pageMargin: Dp,
    bottomExtra: Dp = 0.dp,
    extraStart: Dp = 0.dp,
    topExtra: Dp = 4.dp,
): PaddingValues = PaddingValues(
    start = pageMargin + extraStart,
    top = padding.calculateTopPadding() + topExtra,
    end = pageMargin,
    bottom = padding.calculateBottomPadding() + bottomExtra,
)

@Composable
internal fun auraDetailContentPadding(
    padding: PaddingValues,
    bottom: Int,
    extraStart: Dp = 0.dp,
): PaddingValues = auraPageContentPadding(
    padding = padding,
    pageMargin = LocalAuraLayout.current.pageMargin,
    bottomExtra = bottom.dp,
    extraStart = extraStart,
)

/** 系统省电模式 + 热状态，用于动态降低模糊/装饰帧预算，不改变核心播放与玻璃实时采样。 */
internal data class AuraPowerState(
    val powerSave: Boolean = false,
    val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
)

internal val LocalAuraPowerState = compositionLocalOf { AuraPowerState() }

/** 返回当前帧应使用的模糊质量倍率（读取时可能包含一镜展开状态，不强制根节点订阅）。 */
internal val LocalAuraBlurScale = compositionLocalOf<() -> Float> { { 1f } }

/**
 * 模糊质量分档：
 * - 正常 1.0；
 * - 系统省电 / 中度发热降到约 2/3～7/10；
 * - 一镜展开期间再临时降一档（约 3/4），结束自动恢复；
 * - 底栏 Alive 实时玻璃采样不受影响，只缩小其内部模糊半径/采样成本，不退化为纯色。
 */
internal fun auraBlurScale(
    powerSave: Boolean,
    thermalStatus: Int,
    seamlessTransition: Boolean,
): Float {
    var scale = when {
        thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> .55f
        thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> .68f
        powerSave -> .66f
        else -> 1f
    }
    if (seamlessTransition) scale *= .76f
    return scale.coerceIn(.5f, 1f)
}

@Composable
internal fun rememberAuraPowerState(): AuraPowerState {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun read(): AuraPowerState {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE }
                .getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        } else {
            PowerManager.THERMAL_STATUS_NONE
        }
        return AuraPowerState(powerSave = powerSave, thermalStatus = thermal)
    }
    var state by remember { mutableStateOf(read()) }
    DisposableEffect(context, lifecycle) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                state = read()
            }
        }
        val filter = IntentFilter().apply {
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            PowerManager.OnThermalStatusChangedListener { state = read() }
        } else {
            null
        }
        if (pm != null && thermalListener != null) {
            runCatching { pm.addThermalStatusListener(context.mainExecutor, thermalListener) }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) state = read()
        }
        lifecycle.addObserver(observer)
        state = read()
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            if (pm != null && thermalListener != null) {
                runCatching { pm.removeThermalStatusListener(thermalListener) }
            }
            lifecycle.removeObserver(observer)
        }
    }
    return state
}
