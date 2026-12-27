// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.content.Context
import android.os.Build
import btm.m.auraplayer.BuildConfig
import btm.m.auraplayer.auramix.AuraMixDiag
import btm.m.auraplayer.playback.PlaybackDiag
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 一键诊断包：把性能/卡顿统计、播放停滞诊断、混音日志、崩溃记录与流量消耗合并成一份文本。
 * 用于反馈问题时一次性导出，避免用户在多个导出入口之间来回切换。
 */
object DiagnosticsBundle {
    private const val MAX_SECTION_CHARS = 40_000
    private const val MAX_TOTAL_CHARS = 280_000

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        return "AliveSmusic_Diagnostics_$stamp.txt"
    }

    fun build(context: Context): String {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val sb = StringBuilder()
        sb.appendLine("AliveSmusic 诊断包")
        sb.appendLine("生成时间: $now")
        sb.appendLine("版本: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_DATE}")
        sb.appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine()

        section(sb, "一、全局卡顿 / 帧耗时", runCatching { buildJankSection() }.getOrDefault("（无卡顿统计）"))
        section(sb, "二、播放停滞诊断", runCatching { buildPlaybackSection(context) }.getOrDefault("（暂无播放诊断）"))
        section(sb, "三、混音衔接诊断", runCatching { AuraMixDiag.buildReport(context) }.getOrDefault("（暂无混音日志）"), keepTail = true)
        section(sb, "四、最近崩溃记录", runCatching { buildCrashSection(context) }.getOrDefault("（暂无崩溃记录）"))
        section(sb, "五、流量消耗", runCatching { TrafficUsageReport.buildSection(context) }.getOrDefault("（暂无流量统计）"))

        return if (sb.length > MAX_TOTAL_CHARS) {
            sb.substring(0, MAX_TOTAL_CHARS) + "\n…（诊断包内容过长，已截断）\n"
        } else sb.toString()
    }

    private fun buildJankSection(): String {
        val s = JankRecorder.summary()
        return buildString {
            appendLine("总帧数: ${s.totalFrames} · 超预算帧: ${s.jankFrames} (${String.format(Locale.US, "%.2f", s.jankRatePercent)}%)")
            appendLine("严重卡顿帧: ${s.severeJankFrames} · 平均超时: ${String.format(Locale.US, "%.1f", s.avgJankMs)} ms · 最大帧耗时: ${String.format(Locale.US, "%.1f", s.maxFrameMs)} ms")
            val screens = s.screenJankCounts.entries.sortedByDescending { it.value }.take(8)
            if (screens.isNotEmpty()) {
                appendLine("按页面分布: " + screens.joinToString(" · ") { "${it.key}=${it.value}" })
            }
            val events = s.events.take(16)
            if (events.isNotEmpty()) {
                appendLine("最近 ${events.size} 条卡顿事件:")
                events.forEach { event ->
                    val time = JankRecorder.formatEventTime(event.timestampMs)
                    appendLine(
                        "  [$time] ${event.screen} total=${"%.1f".format(event.totalMs)}ms " +
                            "layout=${"%.1f".format(event.layoutMs)} draw=${"%.1f".format(event.drawMs)} " +
                            "input=${"%.1f".format(event.inputMs)} gpu=${"%.1f".format(event.gpuMs)}ms" +
                            if (event.severe) " [SEVERE]" else ""
                    )
                }
            }
        }.trim()
    }

    private fun buildPlaybackSection(context: Context): String {
        val sink = runCatching { PlaybackDiag.sinkSummary() }.getOrDefault("")
        val live = runCatching { PlaybackDiag.dumpLines().takeLast(120).joinToString("\n") }.getOrDefault("")
        val saved = runCatching { PlaybackDiag.loadLastReport(context) }.getOrDefault("")
        return buildString {
            if (sink.isNotBlank()) appendLine(sink)
            if (live.isNotBlank()) {
                appendLine("---- 当前事件环（最近 120 条）----")
                appendLine(live)
            }
            if (saved.isNotBlank()) {
                appendLine("---- 最近一次停滞/报错落盘 ----")
                appendLine(saved.takeLast(16_000))
            }
        }.trim().ifBlank { "（暂无播放停滞记录）" }
    }

    private fun buildCrashSection(context: Context): String {
        val logs = CrashLogStore.list(context)
        if (logs.isEmpty()) return "（暂无崩溃记录）"
        return buildString {
            appendLine("本机共 ${logs.size} 份崩溃记录，以下为最近 ${minOf(logs.size, 5)} 份：")
            logs.take(5).forEachIndexed { index, file ->
                appendLine()
                appendLine("---- 崩溃记录 ${index + 1}: ${file.name} ----")
                appendLine(CrashLogStore.read(file).take(8_000))
            }
        }.trim()
    }

    private fun section(sb: StringBuilder, title: String, body: String, keepTail: Boolean = false) {
        sb.appendLine("==================================================")
        sb.appendLine(title)
        sb.appendLine("==================================================")
        val safe = if (body.length > MAX_SECTION_CHARS) {
            // V3.9.77: 混音日志要的是「最新」：超长时保留末尾（最新）而不是开头。
            if (keepTail) "…（本节已截断，保留最新部分）\n" + body.takeLast(MAX_SECTION_CHARS)
            else body.take(MAX_SECTION_CHARS) + "\n…（本节已截断）"
        } else body
        sb.appendLine(safe)
        sb.appendLine()
    }
}
