// SPDX-License-Identifier: AGPL-3.0-or-later
// Ported from HyperChanger MainActivity.kt; renderer retained.
package btm.m.auraplayer.ui
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import btm.m.auraplayer.ui.navigation.NavigationMaterial
import btm.m.auraplayer.ui.softGlassSurface
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import kotlinx.coroutines.launch

internal data class SoftGlassHeaderTabsColors(
    val surfaceTint: Color,
    val selectedContainer: Color,
    val selectedContent: Color,
    val unselectedContent: Color,
)

internal fun resolveSoftGlassHeaderTabsColors(
    surface: Color,
    surfaceContainer: Color,
    primary: Color,
    primaryContainer: Color,
    onSurface: Color,
    selectionOpacity: Int = 100,
    dynamicColorEnabled: Boolean = true,
): SoftGlassHeaderTabsColors {
    if (!dynamicColorEnabled) {
        return SoftGlassHeaderTabsColors(
            surfaceTint = surfaceContainer,
            selectedContainer = onSurface.copy(alpha = (.10f * selectionOpacity / 100f).coerceIn(0f, .88f)),
            selectedContent = onSurface,
            unselectedContent = onSurface,
        )
    }
    val dark = surface.luminance() < .5f
    val baseSelectedAlpha = if (dark) .46f else .38f
    return SoftGlassHeaderTabsColors(
        surfaceTint = lerp(surfaceContainer, primaryContainer, if (dark) .22f else .16f),
        selectedContainer = lerp(primaryContainer, primary, if (dark) .28f else .16f)
            .copy(alpha = (baseSelectedAlpha * selectionOpacity / 100f).coerceIn(0f, .88f)),
        selectedContent = primary,
        unselectedContent = onSurface.copy(alpha = .72f),
    )
}

@Composable
internal fun SoftGlassHeaderTabs(
    tabs: List<String>,
    selected: Int,
    navigationStyle: String = "",
    material: NavigationMaterial? = null,
    forceSoft: Boolean = false,
    pillInset: Dp? = null,
    onSelected: (Int) -> Unit,
) = SoftGlassHeaderTabs(tabs, selected, 1f, navigationStyle = navigationStyle, material = material, forceSoft = forceSoft, pillInset = pillInset, onSelected = onSelected)

@Composable
internal fun SoftGlassHeaderTabs(
    tabs: List<String>,
    selected: Int,
    widthScale: Float,
    finalWidthScale: Float = 1f,
    scrollable: Boolean = false,
    navigationStyle: String = "",
    material: NavigationMaterial? = null,
    forceSoft: Boolean = false,
    pillInset: Dp? = null,
    onSelected: (Int) -> Unit,
) {
    if (!forceSoft) {
        when (if (usesHyperGlass() && material != null) AppUiStyle.HYPER else LocalAppUiStyle.current) {
            AppUiStyle.MATERIAL -> {
                MaterialExpressiveSegmentedTabs(
                    tabs = tabs,
                    selected = selected,
                    scrollable = scrollable,
                    onSelected = onSelected,
                )
                return
            }
            AppUiStyle.ONE -> {
                OneUiSegmentedTabs(
                    tabs = tabs,
                    selected = selected,
                    scrollable = scrollable,
                    onSelected = onSelected,
                )
                return
            }
            AppUiStyle.HYPER -> Unit
        }
    }
    val backdrop = LocalToolbarBackdrop.current
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val colorStyle = LocalAppInterfaceStyle.current == AppInterfaceStyle.COLOR
    val glassSpec = material?.let {
        resolveFloatingGlassMaterialSpec(navigationStyle, it, dark, colorStyle)
    }
    val dynamicColorEnabled = LocalAuraColorStyle.current.isDynamicEnabled
    val colors = resolveSoftGlassHeaderTabsColors(
        surface = scheme.surface,
        surfaceContainer = scheme.surfaceContainer,
        primary = scheme.primary,
        primaryContainer = scheme.primaryContainer,
        onSurface = scheme.onSurface,
        selectionOpacity = material?.selectionOpacity ?: 100,
        dynamicColorEnabled = dynamicColorEnabled,
    )
    val surfaceTint by animateColorAsState(colors.surfaceTint, tween(320, easing = FastOutSlowInEasing), label = "tabsSurfaceTint")
    val shape = remember { Capsule() }
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    val glass = if (advancedMaterial && backdrop != null && isRuntimeShaderSupported()) {
        if (forceSoft || usesSoftGlass()) {
            Modifier.softGlassSurface(
                backdrop = backdrop,
                shape = shape,
                fill = surfaceTint,
                dark = dark,
                navigationMaterial = material ?: btm.m.auraplayer.ui.LocalSoftGlassNavigationMaterial.current,
                shadow = if (forceSoft) null else ({ SearchMaterialTokens.shadow(SearchMaterialTokens.Filter, dark) }),
            )
        } else Modifier.drawAppGlassBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                if (glassSpec != null) {
                    blur(glassSpec.blurRadius.toPx())
                    lens(
                        glassSpec.refractionHeight.toPx(),
                        glassSpec.refractionAmount.toPx(),
                        depthEffect = glassSpec.depthEffect,
                        chromaticAberration = glassSpec.chromaticAberration,
                    )
                } else {
                    blur(3.dp.toPx())
                    lens(10.dp.toPx(), 24.dp.toPx(), depthEffect = true, chromaticAberration = true)
                }
            },
            highlight = { Highlight.Default.copy(alpha = glassSpec?.highlightAlpha ?: .62f) },
            onDrawSurface = { drawRect(surfaceTint.copy(alpha = glassSpec?.surfaceAlpha ?: .6f)) },
        )
    } else Modifier.background(if (!advancedMaterial) surfaceTint.copy(alpha = 1f) else surfaceTint, shape)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inset = pillInset ?: LocalAuraLayout.current.pageMargin
        val tabsWidth = ((maxWidth - inset * 2).coerceAtLeast(0.dp) * widthScale).coerceAtMost(maxWidth) * finalWidthScale
        BoxWithConstraints(Modifier.align(Alignment.Center).width(tabsWidth).padding(vertical = 8.dp)) {
        val softShadow = if (forceSoft) {
            Modifier.materialSurfaceShadow(
                shape,
                SearchMaterialTokens.shadow(SearchMaterialTokens.Filter, dark),
                (material ?: btm.m.auraplayer.ui.LocalSoftGlassNavigationMaterial.current).shadowScale(),
            )
        } else Modifier
        Box(
            Modifier.matchParentSize()
                .then(softShadow)
                .then(glass)
                .clip(shape),
        )
        val rowHeight = 53.dp * 0.93f * 0.97f * 0.92f
        if (scrollable && tabs.isNotEmpty()) {
            // 自适应可滚动玻璃分段胶囊：宽度按文案自适应，选中指示块用弹簧滑移，
            // 点击/切换后自动把选中项滚到视口中间；底下的玻璃仍实时采样页面背景。
            val density = LocalDensity.current
            val scrollState = rememberScrollState()
            val safeSelected = selected.coerceIn(0, tabs.lastIndex)
            val itemWidths = remember(tabs) {
                tabs.map { label -> (label.length * 15f + 30f).dp.coerceIn(64.dp, 118.dp) }
            }
            val prefixWidths = remember(itemWidths) {
                var acc = 0.dp
                itemWidths.map { width -> acc.also { acc += width } }
            }
            val totalWidth = itemWidths.fold(0.dp) { acc, width -> acc + width }
            val maxTabWidthPx = with(density) { (itemWidths.maxOrNull() ?: 1.dp).toPx() }.coerceAtLeast(1f)
            val indicatorX = animateFloatAsState(
                targetValue = with(density) { prefixWidths[safeSelected].toPx() } + with(density) { 2.dp.toPx() },
                animationSpec = spring(dampingRatio = .78f, stiffness = 360f),
                label = "scrollTabIndicatorX",
            )
            val indicatorWidth = animateFloatAsState(
                targetValue = with(density) { (itemWidths[safeSelected] - 4.dp).toPx() }.coerceAtLeast(1f),
                animationSpec = spring(dampingRatio = .78f, stiffness = 360f),
                label = "scrollTabIndicatorWidth",
            )
            val viewportWidthPx = with(density) { (maxWidth - 8.dp).toPx() }.coerceAtLeast(1f)
            LaunchedEffect(safeSelected, tabs.size, viewportWidthPx) {
                val itemStart = with(density) { prefixWidths[safeSelected].toPx() }
                val itemWidth = with(density) { itemWidths[safeSelected].toPx() }
                val target = (itemStart - (viewportWidthPx - itemWidth) * .5f).toInt()
                val clamped = target.coerceIn(0, scrollState.maxValue.coerceAtLeast(0))
                if (clamped != scrollState.value) scrollState.animateScrollTo(clamped)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .clip(shape)
                    .horizontalScroll(scrollState),
            ) {
                Box(Modifier.width(totalWidth).height(rowHeight - 8.dp)) {
                    Box(
                        Modifier
                            .width(itemWidths.maxOrNull() ?: 64.dp)
                            .fillMaxHeight()
                            .graphicsLayer {
                                translationX = indicatorX.value
                                scaleX = (indicatorWidth.value / maxTabWidthPx).coerceIn(.05f, 1f)
                                transformOrigin = TransformOrigin(0f, .5f)
                            }
                            .clip(shape)
                            .background(colors.selectedContainer),
                    )
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        tabs.forEachIndexed { index, label ->
                            val active = index == safeSelected
                            val interaction = remember { MutableInteractionSource() }
                            val tabTextColor by animateColorAsState(
                                if (active) colors.selectedContent else colors.unselectedContent,
                                tween(220, easing = FastOutSlowInEasing),
                                label = "tabText$index",
                            )
                            Box(
                                Modifier
                                    .width(itemWidths[index])
                                    .pressScale(interaction, pressedScale = .97f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        role = androidx.compose.ui.semantics.Role.Tab,
                                    ) { onSelected(index) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    color = tabTextColor,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(rowHeight).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                tabs.forEachIndexed { index, label ->
                    val active = index == selected
                    val interaction = remember { MutableInteractionSource() }
                    val tabBackground by animateColorAsState(
                        if (active) colors.selectedContainer else Color.Transparent,
                        tween(220, easing = FastOutSlowInEasing),
                        label = "tabContainer$index",
                    )
                    val tabTextColor by animateColorAsState(
                        if (active) colors.selectedContent else colors.unselectedContent,
                        tween(220, easing = FastOutSlowInEasing),
                        label = "tabText$index",
                    )
                    Box(
                        Modifier.weight(1f)
                            .pressScale(interaction, pressedScale = .97f)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(tabBackground)
                            .clickable(interactionSource = interaction, indication = null) { onSelected(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = tabTextColor,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
        }
    }
    }
}

/**
 * 顶栏分段条随页面滚动收起：只做淡出 + 上移，高度保持不变；
 * 高度收缩 + clipToBounds 会在顶栏底部留下一条硬切线（HyperSona 同款处理）。
 */
@Composable
internal fun CollapsibleTopBarTabs(content: @Composable () -> Unit) {
    val collapse = LocalToolbarCollapsed.current
    Box(
        Modifier.graphicsLayer {
            val away = collapse().coerceIn(0f, 1f)
            translationY = -12.dp.toPx() * away
            alpha = 1f - away
        },
    ) { content() }
}
