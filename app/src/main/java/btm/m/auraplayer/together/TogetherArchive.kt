// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.together

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 一起听结束后用于「存档卡片」的一次会话快照；只含展示用信息，不包含房间码或连接凭据。 */
internal data class TogetherArchiveMember(
    val name: String,
    val isHost: Boolean,
)

internal data class TogetherArchiveSong(
    val key: String,
    val title: String,
    val artist: String,
    val artwork: String,
    val addedBy: String = "",
)

internal data class TogetherArchive(
    val mode: TogetherListenManager.Mode,
    val startedAtWallMs: Long,
    val endedAtWallMs: Long,
    val durationMs: Long,
    val hostName: String,
    val members: List<TogetherArchiveMember>,
    val songs: List<TogetherArchiveSong>,
    val totalSongCount: Int = songs.size,
)

internal val TogetherArchive.modeLabel: String
    get() = when (mode) {
        TogetherListenManager.Mode.P2P -> "跨网直连"
        TogetherListenManager.Mode.LAN -> "同一 Wi-Fi"
    }

private val archiveDateFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd")
private val archiveTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 把会话时长压缩成适合卡片展示的一行文案。 */
internal fun formatTogetherArchiveDuration(durationMs: Long): String {
    val safeMs = durationMs.coerceAtLeast(0L)
    if (safeMs < 60_000L) return "不到 1 分钟"
    val totalMinutes = safeMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours <= 0L -> "$minutes 分钟"
        minutes == 0L -> "$hours 小时"
        else -> "$hours 小时 $minutes 分钟"
    }
}

internal fun formatTogetherArchiveDate(
    wallMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): String = Instant.ofEpochMilli(wallMs).atZone(zone).format(archiveDateFormatter)

/** 卡片副标题：同一会话内展示起止时间 + 总时长；不足 1 分钟时只保留开始时间与简短时长。 */
internal fun formatTogetherArchiveMeta(
    startedAtWallMs: Long,
    endedAtWallMs: Long,
    durationMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val start = Instant.ofEpochMilli(startedAtWallMs).atZone(zone)
    val end = Instant.ofEpochMilli(endedAtWallMs).atZone(zone)
    val duration = formatTogetherArchiveDuration(durationMs)
    if (durationMs.coerceAtLeast(0L) < 60_000L) {
        return "${start.format(archiveTimeFormatter)} · $duration"
    }
    val range = if (start.toLocalDate() == end.toLocalDate()) {
        "${start.format(archiveTimeFormatter)} – ${end.format(archiveTimeFormatter)}"
    } else {
        val endDate = if (start.year == end.year) {
            "${end.monthValue.toString().padStart(2, '0')}.${end.dayOfMonth.toString().padStart(2, '0')}"
        } else {
            end.format(archiveDateFormatter)
        }
        "${start.format(archiveTimeFormatter)} – $endDate ${end.format(archiveTimeFormatter)}"
    }
    return "$range · $duration"
}

/** 成员行：房主带括号标记，超过展示上限时折叠为「等 N 人」，避免卡片被长列表撑开。 */
internal fun togetherArchiveMemberLine(
    members: List<TogetherArchiveMember>,
    limit: Int = 5,
): String {
    if (members.isEmpty()) return "房主"
    val safeLimit = limit.coerceAtLeast(1)
    val visible = members.take(safeLimit).joinToString("、") { member ->
        if (member.isHost) "${member.name}（房主）" else member.name
    }
    val rest = members.size - safeLimit
    return if (rest > 0) "$visible 等 ${members.size} 人" else visible
}
