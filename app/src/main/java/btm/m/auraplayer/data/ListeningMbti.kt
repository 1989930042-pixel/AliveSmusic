// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import java.util.Locale
import kotlin.math.roundToInt

/** 听歌画像 MBTI 的一个维度（例如 E/I），percentA 表示偏向 A 极的百分比（0..100）。 */
data class ListeningMbtiAxis(
    val key: String,
    val name: String,
    val poleA: Char,
    val poleB: Char,
    val labelA: String,
    val labelB: String,
    val percentA: Int,
    val summary: String,
) {
    val dominant: Char get() = if (percentA >= 50) poleA else poleB
    val dominantLabel: String get() = if (percentA >= 50) labelA else labelB
    val dominantPercent: Int get() = if (percentA >= 50) percentA else 100 - percentA
}

data class ListeningMbtiResult(
    val type: String,
    val title: String,
    val tagline: String,
    val axes: List<ListeningMbtiAxis>,
    val analysis: List<String>,
    val keywords: List<String>,
)

/**
 * 仅基于本机听歌统计快照做确定性的 MBTI 风格画像，不依赖网络、不上传任何数据。
 * 指标：探索广度、重复收听占比、时段偏好、歌单/歌手集中度。
 */
internal object ListeningMbtiAnalyzer {
    private val typeTitles = mapOf(
        "ENFP" to "灵感漫游者", "INFP" to "暗夜诗人", "ENFJ" to "氛围制造机", "INFJ" to "深海聆听者",
        "ENTP" to "声音探险家", "INTP" to "解构听众", "ENTJ" to "掌控节拍者", "INTJ" to "结构聆听者",
        "ESFP" to "舞台发光体", "ISFP" to "慵懒鉴赏家", "ESTP" to "现场冲浪者", "ISTP" to "极简循环者",
        "ESTJ" to "秩序守歌人", "ISTJ" to "私藏档案员", "ESFJ" to "分享气氛组", "ISFJ" to "温柔陪伴者",
    )

    fun analyze(snapshot: ListeningArchiveSnapshot): ListeningMbtiResult {
        val plays = snapshot.totalPlayCount.coerceAtLeast(1)
        val unique = snapshot.uniqueTrackCount.coerceAtLeast(0)
        val topSong = snapshot.topSongs.firstOrNull()
        val topSongShare = (topSong?.playCount ?: 0).toFloat() / plays
        val breadth = (unique.toFloat() / plays).coerceIn(0f, 1f)
        val sourceCount = snapshot.sources.size.coerceAtLeast(1)
        val artistCount = snapshot.topArtists.size
        val artistShare = (snapshot.topArtists.firstOrNull()?.playCount ?: 0).toFloat() / plays
        val playlistCount = snapshot.topPlaylists.size
        val activeDays = snapshot.heatmapLevels.count { it > 0 }
        val moment = snapshot.peakTimeSlot

        // E/I：曲库越广、跨音源/歌手越多、播放越不重复，越偏向外向探索 E；反之偏内向沉浸 I。
        val exploration = (
            breadth * 150f + sourceCount * 7f + minOf(18, artistCount * 3) + minOf(8, playlistCount * 2)
        ).roundToInt().coerceIn(0, 100)
        val eiPercent = exploration.coerceIn(20, 80)
        val ei = ListeningMbtiAxis(
            key = "EI",
            name = "能量来源",
            poleA = 'E', poleB = 'I',
            labelA = "开放探索", labelB = "深度沉浸",
            percentA = eiPercent,
            summary = if (eiPercent >= 50) {
                "你愿意把耳朵交给不同的声音：这个周期跨了 $sourceCount 个音源、$unique 首歌，新鲜感本身就是你的电量。"
            } else {
                "你更享受把一首歌听透：重复不会让你厌倦，反而让熟悉的旋律成为稳定的能量来源。"
            },
        )

        // N/S：越不依赖单曲循环、越愿意换歌，越偏向直觉与想象力 N；重复越多越偏向实感 S。
        val novelty = ((1f - (topSongShare * 3.2f).coerceIn(0f, 0.7f)) * 70f + breadth * 55f)
            .roundToInt().coerceIn(15, 85)
        val ns = ListeningMbtiAxis(
            key = "NS",
            name = "感知方式",
            poleA = 'N', poleB = 'S',
            labelA = "想象漫游", labelB = "当下体感",
            percentA = novelty,
            summary = if (novelty >= 50) {
                "你对旋律里的画面与情绪很敏感，喜欢在陌生曲目里寻找新的联想，耳朵总在期待下一次惊喜。"
            } else {
                "你更相信此刻的耳朵：好听的副歌、熟悉的质感、稳定的节拍，比概念和标签更能打动你。"
            },
        )

        // T/F：夜间与傍晚收听、对歌手/单曲的高集中度更偏向情感驱动 F；白天/平稳分布偏向理性 T。
        val nighttime = moment == ListenTimeSlot.LATE_NIGHT || moment == ListenTimeSlot.EVENING
        val feelingRaw = 48f + (if (nighttime) 18 else 0) + (artistShare.coerceAtMost(0.5f) * 44f) +
            (topSongShare.coerceAtMost(0.5f) * 28f)
        val tfPercent = feelingRaw.roundToInt().coerceIn(18, 84)
        val tf = ListeningMbtiAxis(
            key = "TF",
            name = "决策倾向",
            poleA = 'T', poleB = 'F',
            labelA = "理性拆解", labelB = "感受共鸣",
            percentA = 100 - tfPercent,
            summary = if (tfPercent >= 50) {
                "歌单是你的情绪容器：你会因为一句歌词、一个音色反复回到某位歌手身边，听歌首先是在照顾感受。"
            } else {
                "你听歌有自己的筛选逻辑：节奏、结构和完成度先过关，再谈喜不喜欢；歌单像一份被整理过的秩序。"
            },
        )

        // J/P：重复听同一首、稳定回到同一位歌手/歌单，偏向计划性的 J；广泛尝鲜偏向随性的 P。
        val structure = (topSongShare * 130f + artistShare * 55f + (unique.toFloat() / plays) * 45f)
            .roundToInt().coerceIn(18, 82)
        val jp = ListeningMbtiAxis(
            key = "JP",
            name = "生活节奏",
            poleA = 'J', poleB = 'P',
            labelA = "秩序循环", labelB = "随性漫游",
            percentA = structure,
            summary = if (structure >= 50) {
                "你偏爱可重复的安心感：遇到喜欢的歌就把它放进循环，让熟悉的顺序陪自己完成一天。"
            } else {
                "你的播放列表更像即兴路线：想到哪听到哪，愿意让随机和偶遇决定下一首。"
            },
        )

        val axes = listOf(ei, ns, tf, jp)
        val type = axes.joinToString("") { it.dominant.toString() }
        val title = typeTitles[type] ?: "声音旅人"

        val keywords = buildList {
            add(ei.dominantLabel)
            add(ns.dominantLabel)
            add(tf.dominantLabel)
            add(jp.dominantLabel)
            if (sourceCount >= 2) add("跨音源")
            if (activeDays >= 7) add("持续在线")
        }.distinct()

        val analysis = buildList {
            add(
                "这个周期你一共听了 ${formatDurationText(snapshot.totalDurationSec)}，共 ${snapshot.totalPlayCount} 次播放、" +
                    "$unique 首不同的歌，耳朵涉足了 $sourceCount 个音源。",
            )
            if (topSong != null) {
                add(
                    "最常循环的是《${topSong.song.title}》" +
                        (if (topSong.song.artist.isNotBlank()) " - ${topSong.song.artist}" else "") +
                        "，播放 ${topSong.playCount} 次" +
                        (if (topSongShare > 0.01f) "，占全部播放的 ${(topSongShare * 100).roundToInt()}%" else "") + "。",
                )
            }
            snapshot.topArtists.firstOrNull()?.let { artist ->
                add("年度感最强的声音来自 ${artist.name}：累计 ${artist.playCount} 次播放，是你的 ${archivePeriodText(snapshot.period)}偏爱歌手。")
            }
            snapshot.topPlaylists.firstOrNull()?.let { playlist ->
                add("你最常回到的歌单是《${playlist.title}》，共播放 ${playlist.playCount} 次；歌单正在成为你的固定情绪空间。")
            }
            val momentText = when (moment) {
                ListenTimeSlot.MORNING -> "清晨"
                ListenTimeSlot.AFTERNOON -> "午后"
                ListenTimeSlot.EVENING -> "傍晚到夜晚"
                ListenTimeSlot.LATE_NIGHT -> "深夜"
                ListenTimeSlot.NONE -> "不固定时段"
            }
            add(
                "你的收听高峰集中在${momentText}。${if (nighttime) "夜色让音乐更有包裹感，适合慢下来整理思绪。" else "白天的音乐陪你把节奏拉稳，像一条不打扰的背景光。"}" +
                    "综合来看，你更像一个“$title”——${taglineFor(type)}",
            )
        }

        return ListeningMbtiResult(
            type = type,
            title = title,
            tagline = taglineFor(type),
            axes = axes,
            analysis = analysis,
            keywords = keywords,
        )
    }

    private fun formatDurationText(totalSeconds: Long): String {
        val totalMinutes = totalSeconds / 60L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0) "${hours} 小时 ${minutes} 分钟" else "${totalMinutes} 分钟"
    }

    private fun archivePeriodText(period: ArchivePeriod): String = when (period) {
        ArchivePeriod.DAY -> "今日"
        ArchivePeriod.WEEK -> "本周"
        ArchivePeriod.MONTH -> "本月"
        ArchivePeriod.YEAR -> "本年度"
        ArchivePeriod.ALL -> "长期"
    }

    private fun taglineFor(type: String): String = String.format(Locale.ROOT, "%s", when (type.firstOrNull()) {
        'E' -> "你从多元的声音里获得能量，也愿意把好歌分享给身边的人。"
        'I' -> "你在自己的听觉小宇宙里充电，安静却非常笃定。"
        else -> "你按自己的节奏听歌，不追赶潮流，只收藏真正有触动的瞬间。"
    })
}
