// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * 集中动效参数表（借鉴 PEACE-MUSIC 的 MotionSpecs）。
 *
 * 这里只收拢「同一个弹簧指纹在多处重复出现」的规格，数值与迁移前的内联参数逐位一致，
 * 迁移本身不改变任何时长、回弹或缓动，因此不会影响帧率与手感。
 * 使用泛型工厂而不是常量，是为了让 Compose 按调用点期望类型（Float / Dp / IntSize / IntOffset…）
 * 自动推断出 SpringSpec<T> 或 TweenSpec<T>，避免为每种类型各写一份常量。
 */
internal val LocalReduceMotion = compositionLocalOf { false }

internal object AuraMotion {
    @Volatile private var reducedMotion = false
    internal fun setReducedMotion(value: Boolean) { reducedMotion = value }
    internal val reduced: Boolean get() = reducedMotion

    /** 通用时长、缓动与入场位移常量：字面值沿用旧实现，避免统一参数时改变手感。 */
    const val MicroMs = 120
    const val ShortMs = 180
    const val QuickFadeMs = 220
    const val MediumMs = 240
    const val StandardMs = 280
    const val RevealMs = 300
    const val TrackChangeMs = 300
    const val SheetMs = 320
    const val PressScale = 0.94f
    const val StaggerStepMs = 26L
    const val RevealRiseDp = 14f
    val StandardEasing = FastOutSlowInEasing

    /** 面板 / 侧栏内容的进出手感：轻微回弹，适合容器尺寸与滑入动画。 */
    fun <T> standard(): SpringSpec<T> = spring(dampingRatio = StandardDamping, stiffness = StandardStiffness)

    /** 拖拽松手后的归位弹簧：比 standard 更硬一点，回中更快。 */
    fun <T> settle(): SpringSpec<T> = spring(dampingRatio = SettleDamping, stiffness = SettleStiffness)

    /** 拖拽跟手回弹：更弹、更快，用于跟手拖到一半松开的复位。 */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = SnappyDamping, stiffness = SnappyStiffness)

    /** 底部面板 / 弹出条的入场弹簧。 */
    fun <T> sheet(): SpringSpec<T> = spring(dampingRatio = SheetDamping, stiffness = SheetStiffness)

    /** 通用短补间淡入：默认 220ms，开启「减少动效」时立即完成。 */
    fun <T> quickFade(durationMs: Int = QuickFadeMs): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else durationMs,
        easing = FastOutSlowInEasing,
    )

    /** 通用标准补间：默认 280ms，开启「减少动效」时立即完成。 */
    fun <T> standardTween(durationMs: Int = StandardMs): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else durationMs,
        easing = FastOutSlowInEasing,
    )

    /** 按压回弹：与 pressBounce 统一的 0.94 → 1 手感。 */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = .8f, stiffness = 600f)

    /** 按「减少动效」开关缩放补间时长（0 表示直接到位）。 */
    fun <T> scaledTween(
        durationMs: Int,
        delayMillis: Int = 0,
        easing: Easing = FastOutSlowInEasing,
    ): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else durationMs,
        delayMillis = if (reducedMotion) 0 else delayMillis,
        easing = easing,
    )

    const val StandardDamping = 0.86f
    const val StandardStiffness = 280f
    const val SettleDamping = 0.86f
    const val SettleStiffness = 420f
    const val SnappyDamping = 0.84f
    const val SnappyStiffness = 420f
    const val SheetDamping = 0.82f
    const val SheetStiffness = 460f

    /** 一镜展开/收起/预测返回弹簧规格，统一由 AuraMotion 提供。 */
    const val SeamlessVisibilityThreshold = .0002f
    const val SeamlessRecoverVisibilityThreshold = .0005f
    const val SeamlessOpenDamping = .94f
    const val SeamlessOpenStiffness = 340f
    const val SeamlessCloseDamping = .96f
    const val SeamlessCloseStiffness = 390f
    const val SeamlessRecoverDamping = .88f
    const val SeamlessRecoverStiffness = 360f

    fun seamlessOpen(speed: Float): SpringSpec<Float> = spring(
        dampingRatio = SeamlessOpenDamping,
        stiffness = (SeamlessOpenStiffness * speed * speed).coerceIn(90f, 1600f),
        visibilityThreshold = SeamlessVisibilityThreshold,
    )

    fun seamlessClose(speed: Float): SpringSpec<Float> = spring(
        dampingRatio = SeamlessCloseDamping,
        stiffness = (SeamlessCloseStiffness * speed * speed).coerceIn(100f, 1800f),
        visibilityThreshold = SeamlessVisibilityThreshold,
    )

    fun seamlessRecover(speed: Float): SpringSpec<Float> = spring(
        dampingRatio = SeamlessRecoverDamping,
        stiffness = (SeamlessRecoverStiffness * speed * speed).coerceIn(100f, 1800f),
        visibilityThreshold = SeamlessRecoverVisibilityThreshold,
    )

    const val CoverflowDamping = .86f
    const val CoverflowStiffness = 320f
    const val CoverflowSnapDamping = .88f
    const val CoverflowSnapStiffness = 360f

    /** 首页 CoverFlow 甩动后的吸附弹簧。 */
    fun <T> coverflowSettle(): SpringSpec<T> = spring(
        dampingRatio = CoverflowDamping,
        stiffness = CoverflowStiffness,
    )

    /** 播放器 CoverFlow 外部切页/分页吸附弹簧。 */
    fun <T> coverflowSnap(): SpringSpec<T> = spring(
        dampingRatio = CoverflowSnapDamping,
        stiffness = CoverflowSnapStiffness,
    )

    /** 列表项错峰揭示：统一限制最大延迟步数，避免长列表末尾等待过久。 */
    fun <T> staggeredReveal(index: Int, maxSteps: Int = 6, durationMs: Int = RevealMs): TweenSpec<T> =
        scaledTween(durationMs, delayMillis = index.coerceIn(0, maxSteps) * StaggerStepMs.toInt())

    /** 共享元素/一镜展开内容淡入窗口（进度区间内的平滑过渡用，单位与进度一致）。 */
    const val HeroContentFadeStart = .04f
    const val HeroContentFadeEnd = .30f
    const val SourceSnapshotFadeStart = .10f
    const val SourceSnapshotFadeEnd = .44f
}