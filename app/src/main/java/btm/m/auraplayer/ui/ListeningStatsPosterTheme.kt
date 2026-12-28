// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.ui.graphics.Color
import btm.m.auraplayer.data.ArchivePeriod

/**
 * 周期海报配色与主标题字级：年度暖橙 Replay、月度冰蓝大月份数字、本周紫靛 WEEKLY。
 * 统一后的听歌海报（侧边栏与听歌统计共用 ListeningPosterSheet）复用这套周期调色板。
 */
internal data class StatsPosterTheme(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val accentA: Color,
    val accentB: Color,
    val headlineSize: Int,
    val headlineTracking: Float,
)

internal fun statsPosterTheme(period: ArchivePeriod): StatsPosterTheme = when (period) {
    ArchivePeriod.YEAR -> StatsPosterTheme(
        bgTop = Color(0xFFF28A58),
        bgMid = Color(0xFFC5494D),
        bgBottom = Color(0xFF190B12),
        accentA = Color(0xFFFFD592),
        accentB = Color(0xFFFFBCAB),
        headlineSize = 50,
        headlineTracking = -1.4f,
    )
    ArchivePeriod.MONTH -> StatsPosterTheme(
        bgTop = Color(0xFF7FD7F5),
        bgMid = Color(0xFF2B6FC0),
        bgBottom = Color(0xFF07172C),
        accentA = Color(0xFFA9F1FF),
        accentB = Color(0xFFB9C8FF),
        headlineSize = 82,
        headlineTracking = -3.5f,
    )
    ArchivePeriod.WEEK -> StatsPosterTheme(
        bgTop = Color(0xFFA88CFF),
        bgMid = Color(0xFF5A39BF),
        bgBottom = Color(0xFF0E0A24),
        accentA = Color(0xFFFFB6E3),
        accentB = Color(0xFFD4C4FF),
        headlineSize = 40,
        headlineTracking = -0.8f,
    )
    ArchivePeriod.DAY -> StatsPosterTheme(
        bgTop = Color(0xFF6E7DE8),
        bgMid = Color(0xFF4746A6),
        bgBottom = Color(0xFF0A0B18),
        accentA = Color(0xFFBCE7FF),
        accentB = Color(0xFFC9C4FF),
        headlineSize = 42,
        headlineTracking = -0.8f,
    )
    ArchivePeriod.ALL -> StatsPosterTheme(
        bgTop = Color(0xFF6E7DE8),
        bgMid = Color(0xFF3D3F91),
        bgBottom = Color(0xFF0A0B18),
        accentA = Color(0xFFD5CEFF),
        accentB = Color(0xFFFFC8D8),
        headlineSize = 40,
        headlineTracking = -0.8f,
    )
}
