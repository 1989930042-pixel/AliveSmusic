// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ListenTimeSlot
import btm.m.auraplayer.data.ListeningArchiveSnapshot

/** 听歌统计页与海报共用的周期文案，确保导出文案跟随当前年度/月度/周周期。 */
internal data class StatsPosterCopy(
    val kicker: String,
    val headline: String,
    val subline: String,
    val title: String,
    val badge: String,
    val rankTitle: String,
    val topSongLabel: String,
    val topArtistLabel: String,
    val topCollectionLabel: String,
    val activeLabel: String,
    val footerTag: String,
)

internal fun statsPosterCopy(snapshot: ListeningArchiveSnapshot): StatsPosterCopy {
    val label = snapshot.dateLabel.takeIf { it.isNotBlank() } ?: statsPeriodLongLabel(snapshot.period)
    val year = Regex("\\d{4}").find(label)?.value
    return when (snapshot.period) {
        ArchivePeriod.YEAR -> {
            val displayYear = year ?: "2026"
            StatsPosterCopy(
                kicker = "YOUR YEAR IN MUSIC",
                headline = "Replay'${displayYear.takeLast(2)}",
                subline = "你的 $displayYear 年度故事",
                title = "年度听歌报告",
                badge = "年度",
                rankTitle = "$displayYear 年度最爱歌手榜",
                topSongLabel = "年度单曲",
                topArtistLabel = "年度歌手",
                topCollectionLabel = "年度歌单",
                activeLabel = "年度活跃时刻",
                footerTag = "年度回顾",
            )
        }
        ArchivePeriod.MONTH -> {
            val month = label.substringAfterLast('.', "").filter { it.isDigit() }.padStart(2, '0').takeIf { it != "00" } ?: "本月"
            StatsPosterCopy(
                kicker = listOfNotNull(year, "MONTHLY REPORT").joinToString(" · "),
                headline = month,
                subline = "$label 月度报告",
                title = "我的月度听歌报告",
                badge = "月度",
                rankTitle = "$label 最爱歌手榜",
                topSongLabel = "本月最常听",
                topArtistLabel = "本月歌手",
                topCollectionLabel = "本月歌单",
                activeLabel = "本月活跃时刻",
                footerTag = "月度回顾",
            )
        }
        ArchivePeriod.WEEK -> StatsPosterCopy(
            kicker = "WEEKLY WRAPPED",
            headline = "WEEKLY",
            subline = label,
            title = "我的本周听歌报告",
            badge = "本周",
            rankTitle = "本周最爱歌手榜",
            topSongLabel = "本周循环",
            topArtistLabel = "本周歌手",
            topCollectionLabel = "本周歌单",
            activeLabel = "本周活跃时刻",
            footerTag = "周度回顾",
        )
        ArchivePeriod.DAY -> StatsPosterCopy(
            kicker = "DAILY WRAPPED",
            headline = "TODAY",
            subline = label,
            title = "今日听歌记录",
            badge = "今日",
            rankTitle = "今日最爱歌手榜",
            topSongLabel = "今日单曲",
            topArtistLabel = "今日歌手",
            topCollectionLabel = "今日歌单",
            activeLabel = "今日活跃时刻",
            footerTag = "今日回顾",
        )
        ArchivePeriod.ALL -> StatsPosterCopy(
            kicker = "ALL TIME",
            headline = "ALL TIME",
            subline = label,
            title = "全部听歌记录",
            badge = "全部",
            rankTitle = "全部最爱歌手榜",
            topSongLabel = "最常听单曲",
            topArtistLabel = "最常听歌手",
            topCollectionLabel = "最常听歌单",
            activeLabel = "活跃时刻",
            footerTag = "听歌记录",
        )
    }
}


/** 海报背景水印：年度用四位年份，月度用大月份数字，周/日/全部用短英文周期词。 */
internal fun statsPosterWatermark(period: ArchivePeriod, copy: StatsPosterCopy, dateLabel: String): String = when (period) {
    ArchivePeriod.YEAR -> Regex("\\d{4}").find(dateLabel)?.value ?: "2026"
    ArchivePeriod.MONTH -> copy.headline
    ArchivePeriod.WEEK -> "WEEK"
    ArchivePeriod.DAY -> "DAY"
    ArchivePeriod.ALL -> "ALL"
}

internal fun statsWeekdayLabel(weekday: Int?): String = when (weekday) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> "—"
}

internal fun statsWeekdayEnglish(weekday: Int?): String = when (weekday) {
    1 -> "MONDAY"
    2 -> "TUESDAY"
    3 -> "WEDNESDAY"
    4 -> "THURSDAY"
    5 -> "FRIDAY"
    6 -> "SATURDAY"
    7 -> "SUNDAY"
    else -> ""
}

internal fun statsTimeSlotEnglish(slot: ListenTimeSlot): String = when (slot) {
    ListenTimeSlot.MORNING -> "MORNING"
    ListenTimeSlot.AFTERNOON -> "AFTERNOON"
    ListenTimeSlot.EVENING -> "EVENING"
    ListenTimeSlot.LATE_NIGHT -> "LATE NIGHT"
    ListenTimeSlot.NONE -> ""
}

internal fun statsActiveTimeLabel(snapshot: ListeningArchiveSnapshot): String {
    val weekday = snapshot.peakWeekday?.let(::statsWeekdayLabel)
    val slot = statsTimeSlotLabel(snapshot.peakTimeSlot).takeIf { it != "—" }
    return listOfNotNull(weekday, slot).joinToString(" ").ifBlank { "—" }
}

internal fun statsActiveTimeEnglish(snapshot: ListeningArchiveSnapshot): String {
    val weekday = statsWeekdayEnglish(snapshot.peakWeekday).takeIf { it.isNotBlank() }
    val slot = statsTimeSlotEnglish(snapshot.peakTimeSlot).takeIf { it.isNotBlank() }
    return listOfNotNull(weekday, slot).joinToString(" · ")
}

/** 听歌统计页与海报共用的黑胶圆盘：同心纹路 + 中心封面槽。 */
@Composable
internal fun StatsVinylDisc(
    modifier: Modifier = Modifier,
    discColor: Color = Color(0xFF0C0D14),
    grooveColor: Color = Color.White.copy(alpha = 0.12f),
    rimColor: Color = Color.White.copy(alpha = 0.22f),
    center: @Composable BoxScope.() -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(discColor, radius, Offset(size.width / 2f, size.height / 2f))
            val centerPoint = Offset(size.width / 2f, size.height / 2f)
            listOf(0.46f, 0.56f, 0.66f, 0.76f, 0.86f).forEachIndexed { index, fraction ->
                drawCircle(
                    color = grooveColor.copy(alpha = grooveColor.alpha * if (index % 2 == 0) 1f else 0.62f),
                    radius = radius * fraction,
                    center = centerPoint,
                    style = Stroke(width = (size.minDimension * 0.008f).coerceAtLeast(1f)),
                )
            }
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = 205f,
                sweepAngle = 55f,
                useCenter = false,
                topLeft = Offset(size.width / 2f - radius * 0.88f, size.height / 2f - radius * 0.88f),
                size = androidx.compose.ui.geometry.Size(radius * 1.76f, radius * 1.76f),
                style = Stroke(width = (size.minDimension * 0.025f).coerceAtLeast(1.5f)),
            )
            drawCircle(rimColor, radius * 0.985f, centerPoint, style = Stroke((size.minDimension * 0.012f).coerceAtLeast(1f)))
        }
        Box(
            Modifier.fillMaxSize(0.46f).clip(CircleShape).background(Color.Black.copy(alpha = 0.36f)),
            contentAlignment = Alignment.Center,
            content = center,
        )
    }
}
