package btm.m.auraplayer.ui

import btm.m.auraplayer.vocalsep.VocalSepManager
import kotlin.math.abs
import kotlin.math.roundToInt

/** 设置页/操作栏共用的实时分离状态文案。 */
internal fun vocalSepSummaryText(
    strength: Float,
    enabled: Boolean,
    available: Boolean,
): String {
    val c = strength.coerceIn(0f, 1f)
    return when {
        !available -> tr("vocal_sep_unavailable", "分离模型不可用")
        !enabled || abs(c - VocalSepManager.CENTER_STRENGTH) <= 0.02f ->
            tr("vocal_sep_original", "原声 · 未分离")
        c > VocalSepManager.CENTER_STRENGTH -> tr("vocal_sep_keep_accompaniment", "保留伴奏 · 去人声 %d%%")
            .format(((c - VocalSepManager.CENTER_STRENGTH) * 200f).roundToInt().coerceIn(0, 100))
        else -> tr("vocal_sep_keep_vocals", "保留人声 · 去伴奏 %d%%")
            .format(((VocalSepManager.CENTER_STRENGTH - c) * 200f).roundToInt().coerceIn(0, 100))
    }
}

// V3.9.78: 原「伴奏分离设置」子页面已移除，分离方向与强度滑块直接展开在
// AudioPreferencesPage 的「实时人声与伴奏分离」开关下方（同一份 VocalSepManager 持久化状态）。
// 播放页右侧麦克风胶囊与「更多」面板里的调节入口保持不变。