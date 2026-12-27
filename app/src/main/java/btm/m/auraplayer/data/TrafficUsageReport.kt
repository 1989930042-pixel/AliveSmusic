// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.net.TrafficStats
import btm.m.auraplayer.BuildConfig
import btm.m.auraplayer.playback.NextTrackPreloadPolicy
import btm.m.auraplayer.playback.PlaybackAudioCache
import btm.m.auraplayer.playback.PlaybackPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TreeMap

/**
 * 流量消耗导出：记录本应用 UID 自开机累计与本次进程启动以来的收发流量，并附当前网络类型、
 * 音频缓存占用与流量相关播放设置，便于定位“流量消耗多”的反馈。
 *
 * 已授权“使用情况访问”（PACKAGE_USAGE_STATS）时，额外通过 NetworkStatsManager 导出本应用
 * Wi-Fi / 移动网络拆分与系统时间桶明细；未授权时只导出 TrafficStats 的 UID 合计流量。
 */
object TrafficUsageReport {
    private data class Baseline(
        val uidRxBytes: Long?,
        val uidTxBytes: Long?,
        val uidRxPackets: Long?,
        val uidTxPackets: Long?,
        val elapsedMs: Long,
        val wallMs: Long,
    )

    private data class UsageBucket(
        val startMs: Long,
        val endMs: Long,
        val rxBytes: Long,
        val txBytes: Long,
    )

    private data class QueryResult(
        val buckets: List<UsageBucket>?,
        val error: String?,
    )

    private data class WindowStats(
        val label: String,
        val wifi: QueryResult,
        val mobile: QueryResult,
    )

    @Volatile
    private var baseline: Baseline? = null

    /** 在 Application.onCreate 尽早调用，作为“本次进程启动以来流量”的基线。 */
    fun markProcessStart() {
        if (baseline != null) return
        val uid = Process.myUid()
        baseline = Baseline(
            uidRxBytes = uidStat { TrafficStats.getUidRxBytes(uid) },
            uidTxBytes = uidStat { TrafficStats.getUidTxBytes(uid) },
            uidRxPackets = uidStat { TrafficStats.getUidRxPackets(uid) },
            uidTxPackets = uidStat { TrafficStats.getUidTxPackets(uid) },
            elapsedMs = SystemClock.elapsedRealtime(),
            wallMs = System.currentTimeMillis(),
        )
    }

    /** 是否已授予系统“使用情况访问”权限（用于 NetworkStatsManager 明细查询）。 */
    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }.getOrDefault(false)

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        return "AliveSmusic_Traffic_$stamp.txt"
    }

    /** 独立导出的流量报告（带报告头和版本/设备信息）。 */
    fun build(context: Context): String {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val sb = StringBuilder()
        sb.appendLine("AliveSmusic 流量消耗报告")
        sb.appendLine("生成时间: $now")
        sb.appendLine("版本: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_DATE}")
        sb.appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine()
        sb.append(buildSection(context))
        return sb.toString()
    }

    /** 合并进一键诊断包的流量消耗分节（不含外层报告头）。 */
    fun buildSection(context: Context): String {
        val uid = Process.myUid()
        val pid = Process.myPid()
        val base = baseline
        val usageAccess = hasUsageAccess(context)
        val uidRx = uidStat { TrafficStats.getUidRxBytes(uid) }
        val uidTx = uidStat { TrafficStats.getUidTxBytes(uid) }
        val uidRxPackets = uidStat { TrafficStats.getUidRxPackets(uid) }
        val uidTxPackets = uidStat { TrafficStats.getUidTxPackets(uid) }
        val processRx = delta(uidRx, base?.uidRxBytes)
        val processTx = delta(uidTx, base?.uidTxBytes)
        val processRxPackets = delta(uidRxPackets, base?.uidRxPackets)
        val processTxPackets = delta(uidTxPackets, base?.uidTxPackets)
        val uptimeMs = SystemClock.elapsedRealtime()
        val processElapsedMs = base?.let { (uptimeMs - it.elapsedMs).coerceAtLeast(0L) }
        val totalRx = stat { TrafficStats.getTotalRxBytes() }
        val totalTx = stat { TrafficStats.getTotalTxBytes() }
        val mobileRx = stat { TrafficStats.getMobileRxBytes() }
        val mobileTx = stat { TrafficStats.getMobileTxBytes() }
        val prefs = runCatching { PlaybackPreferences(context) }.getOrNull()
        val cacheBytes = runCatching { PlaybackAudioCache.size(context) }.getOrNull()
        val network = currentNetwork(context)
        val history = runCatching { context.getSharedPreferences("traffic_report_history", Context.MODE_PRIVATE) }.getOrNull()
        val prevRx = history?.getLong("uid_rx", -1L)?.takeIf { it >= 0L }
        val prevTx = history?.getLong("uid_tx", -1L)?.takeIf { it >= 0L }
        val prevWall = history?.getLong("wall_ms", -1L)?.takeIf { it > 0L }
        val nowWall = System.currentTimeMillis()

        val report = buildString {
            appendLine("口径: Android TrafficStats 提供本应用 UID 自开机/本次进程的合计流量；")
            appendLine("      网络类型细分由系统 NetworkStatsManager 按时间桶返回，依赖“使用情况访问”权限。")
            appendLine(
                "使用情况访问权限: " + if (usageAccess) "已授权"
                else "未授权（仅能导出 UID 合计流量；在 诊断与导出 → 使用情况访问权限 开启后可查看 Wi-Fi / 移动网络与时间桶明细）",
            )
            appendLine("UID: $uid · PID: $pid")
            appendLine(
                if (base != null) {
                    "本次进程启动: ${formatTime(base.wallMs)} · 已运行 ${formatDuration(processElapsedMs)}"
                } else {
                    "本次进程启动: 未记录启动基线（本次进程增量不可用）"
                },
            )
            appendLine(
                "本次进程启动以来流量: 接收 ${formatBytesWithExact(processRx)} · 发送 ${formatBytesWithExact(processTx)} · " +
                    "合计 ${formatBytesWithExact(sumBytes(processRx, processTx))}",
            )
            appendLine("  本次进程数据包: 收 ${formatPackets(processRxPackets)} · 发 ${formatPackets(processTxPackets)}")
            appendLine(
                "本应用 UID 自开机累计: 接收 ${formatBytesWithExact(uidRx)} · 发送 ${formatBytesWithExact(uidTx)} · " +
                    "合计 ${formatBytesWithExact(sumBytes(uidRx, uidTx))}",
            )
            appendLine("  自开机数据包: 收 ${formatPackets(uidRxPackets)} · 发 ${formatPackets(uidTxPackets)}")
            if (prevRx != null && prevTx != null && uidRx != null && uidTx != null && prevWall != null) {
                val dRx = delta(uidRx, prevRx)
                val dTx = delta(uidTx, prevTx)
                val interval = (nowWall - prevWall).coerceAtLeast(0L)
                appendLine(
                    "自上次导出以来（TrafficStats UID 增量，间隔 ${formatDuration(interval)}）: " +
                        "接收 ${formatBytesWithExact(dRx)} · 发送 ${formatBytesWithExact(dTx)} · " +
                        "合计 ${formatBytesWithExact(sumBytes(dRx, dTx))}",
                )
            } else {
                appendLine("自上次导出以来（TrafficStats UID 增量）: 首次导出或上次记录不可用")
            }
            appendLine("系统全网自开机累计（若系统开放）: 接收 ${formatBytesWithExact(totalRx)} · 发送 ${formatBytesWithExact(totalTx)}")
            appendLine("系统移动网络自开机累计（若系统开放）: 接收 ${formatBytesWithExact(mobileRx)} · 发送 ${formatBytesWithExact(mobileTx)}")
            appendLine("当前网络: ${network.type} · ${if (network.metered) "计费网络" else "不计费网络"}" +
                (network.validated?.let { " · 已验证=$it" } ?: ""))
            appendLine("音频缓存占用: ${formatBytesWithExact(cacheBytes)}" +
                (prefs?.let { " · 缓存上限 ${it.audioCacheMaxMb} MB" } ?: ""))
            TrafficMeter.formatLines().forEach { appendLine(it) }
            if (prefs != null) {
                appendLine("流量相关设置:")
                appendLine("  默认音质: 网易=${prefs.neteaseQuality.level} · QQ=${prefs.qqQuality.level} · 酷狗=${prefs.kugouQuality.level}")
                appendLine(
                    "  移动网络自动降档: " +
                        if (prefs.cellularAutoDowngrade) "开启（上限 ${prefs.cellularDowngradeQuality.level}）"
                        else "关闭（跟随默认音质）",
                )
                appendLine("  下一首预加载: ${preloadPolicyLabel(prefs.nextTrackPreload)}")
                appendLine("  Wi-Fi 才加载动态封面: ${if (prefs.wifiOnlyMotionCover) "开启" else "关闭"}")
                appendLine("  智能换源: ${if (prefs.smartSourceSwitch) "开启" else "关闭"}")
            } else {
                appendLine("流量相关设置: 读取失败")
            }
            if (usageAccess) {
                appendLine()
                appendLine(
                    runCatching { buildNetworkDetail(context, uid, base?.wallMs) }
                        .getOrElse { "网络明细: 生成失败（${it.javaClass.simpleName}）" },
                )
                appendLine("口径校验: TrafficStats UID 合计是系统对应用 UID 的总账（Wi-Fi+移动）；NetworkStatsManager 按 2 小时时间桶返回，当前未闭合的时间桶可能显示 0 B，和系统移动网络累计/TrafficStats 存在口径差异时以 TrafficStats UID 增量为准。")
            } else {
                appendLine("网络明细: 未导出（未授予使用情况访问权限）")
            }
        }.trim()
        if (history != null && uidRx != null && uidTx != null) {
            runCatching {
                history.edit()
                    .putLong("uid_rx", uidRx)
                    .putLong("uid_tx", uidTx)
                    .putLong("wall_ms", nowWall)
                    .apply()
            }
        }
        return report
    }

    private fun buildNetworkDetail(context: Context, uid: Int, baseWallMs: Long?): String {
        val manager = runCatching { context.getSystemService(NetworkStatsManager::class.java) }.getOrNull()
            ?: return "网络明细: 当前系统不支持 NetworkStatsManager"
        val now = System.currentTimeMillis()
        val bootWallMs = (now - SystemClock.elapsedRealtime()).coerceAtMost(now)
        val windows = ArrayList<Pair<String, Long>>()
        windows += "自开机以来" to bootWallMs
        val todayStart = startOfDayMs(now)
        if (todayStart > bootWallMs) windows += "今日" to todayStart
        if (baseWallMs != null && baseWallMs > bootWallMs && baseWallMs < now) {
            windows += "本次进程启动以来" to baseWallMs
        }
        val stats = windows.map { (label, startMs) ->
            WindowStats(
                label = label,
                wifi = queryBuckets(manager, ConnectivityManager.TYPE_WIFI, startMs, now, uid),
                mobile = queryBuckets(manager, ConnectivityManager.TYPE_MOBILE, startMs, now, uid),
            )
        }
        return buildString {
            appendLine("使用情况访问明细（NetworkStatsManager，系统按时间桶返回，与 TrafficStats 合计可能存在少量误差）:")
            stats.forEach { window ->
                appendLine("  ${window.label}:")
                val wifiLine = formatQueryLine("Wi-Fi", window.wifi)
                val mobileLine = formatQueryLine("移动网络", window.mobile)
                appendLine("    $wifiLine")
                appendLine("    $mobileLine")
                if (window.label == "本次进程启动以来" && isZeroResult(window.wifi) && isZeroResult(window.mobile)) {
                    appendLine("    ↑ 注意：当前 2 小时时间桶尚未闭合时系统不会返回该窗口流量，0 B 不代表本次进程未使用流量；请以下方 TrafficStats UID 增量/分功能 HTTP 埋点为准。")
                }
            }
            appendLine("  说明: 每个时间桶为系统统计窗口；当前所在窗口尚未闭合时可能暂不包含最近流量，新导出的报告在窗口闭合后可看到该桶。")
            appendLine("  时间桶明细（自开机以来，仅展示有流量的时间桶，最多最近 48 段）:")
            appendTimeline(this, stats.first().wifi, stats.first().mobile)
        }.trimEnd()
    }

    private fun queryBuckets(
        manager: NetworkStatsManager,
        networkType: Int,
        startMs: Long,
        endMs: Long,
        uid: Int,
    ): QueryResult {
        if (endMs <= startMs) return QueryResult(emptyList(), null)
        return runCatching {
            val stats = manager.queryDetailsForUid(networkType, null, startMs, endMs, uid)
            val rows = ArrayList<UsageBucket>()
            try {
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    if (!stats.getNextBucket(bucket)) break
                    if (bucket.startTimeStamp > 0L) {
                        rows += UsageBucket(
                            startMs = bucket.startTimeStamp,
                            endMs = bucket.endTimeStamp,
                            rxBytes = bucket.rxBytes.coerceAtLeast(0L),
                            txBytes = bucket.txBytes.coerceAtLeast(0L),
                        )
                    }
                }
            } finally {
                runCatching { stats.close() }
            }
            QueryResult(rows, null)
        }.getOrElse { e ->
            val message = (e.message ?: "").replace('\n', ' ').take(100)
            QueryResult(null, e.javaClass.simpleName + if (message.isBlank()) "" else ": $message")
        }
    }

    private fun isZeroResult(result: QueryResult): Boolean {
        val buckets = result.buckets ?: return false
        return buckets.sumOf { it.rxBytes + it.txBytes } == 0L
    }

    private fun formatQueryLine(label: String, result: QueryResult): String {
        val buckets = result.buckets
            ?: return "$label: 不可用（${result.error ?: "系统未返回数据"}）"
        val rx = buckets.sumOf { it.rxBytes }
        val tx = buckets.sumOf { it.txBytes }
        return "$label: 接收 ${formatBytesWithExact(rx)} · 发送 ${formatBytesWithExact(tx)} · 合计 ${formatBytesWithExact(rx + tx)}"
    }

    private fun appendTimeline(out: StringBuilder, wifi: QueryResult, mobile: QueryResult) {
        val map = TreeMap<Pair<Long, Long>, LongArray>(
            compareBy<Pair<Long, Long>> { it.first }.thenBy { it.second },
        )
        fun add(result: QueryResult, rxIndex: Int) {
            result.buckets?.forEach { bucket ->
                val totals = map.getOrPut(bucket.startMs to bucket.endMs) { LongArray(4) }
                totals[rxIndex] += bucket.rxBytes
                totals[rxIndex + 1] += bucket.txBytes
            }
        }
        add(wifi, 0)
        add(mobile, 2)
        val rows = map.entries.filter { entry -> entry.value.any { it > 0L } }
        if (rows.isEmpty()) {
            out.appendLine("    （没有可用时间桶；可能未授权、系统限流或时间范围过短）")
            return
        }
        val shown = rows.takeLast(48)
        if (rows.size > shown.size) out.appendLine("    （省略较早 ${rows.size - shown.size} 个时间桶）")
        shown.forEach { entry ->
            val (range, totals) = entry
            out.appendLine(
                "    [${formatRange(range.first, range.second)}] " +
                    "Wi-Fi 收 ${formatBytes(totals[0])}/发 ${formatBytes(totals[1])} · " +
                    "移动 收 ${formatBytes(totals[2])}/发 ${formatBytes(totals[3])}",
            )
        }
    }

    private fun startOfDayMs(nowMs: Long): Long = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun formatRange(startMs: Long, endMs: Long): String {
        val sameDay = SimpleDateFormat("yyyyMMdd", Locale.ROOT).apply { timeZone = java.util.TimeZone.getDefault() }
        val start = SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(Date(startMs))
        val end = if (sameDay.format(Date(startMs)) == sameDay.format(Date(endMs))) {
            SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(endMs))
        } else {
            SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(Date(endMs))
        }
        return "$start ~ $end"
    }

    internal fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "不可用"
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = -1
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        val pattern = if (value >= 100.0) "%.1f %s" else "%.2f %s"
        return String.format(Locale.US, pattern, value, units[unitIndex])
    }

    private fun formatBytesWithExact(bytes: Long?): String =
        if (bytes == null || bytes < 0L) "不可用" else "${formatBytes(bytes)} (${bytes} B)"

    private fun formatPackets(packets: Long?): String =
        if (packets == null || packets < 0L) "不可用" else "${String.format(Locale.US, "%,d", packets)} 个"

    private fun sumBytes(first: Long?, second: Long?): Long? =
        if (first != null && first >= 0L && second != null && second >= 0L) first + second else null

    private fun delta(current: Long?, base: Long?): Long? =
        if (current != null && current >= 0L && base != null && base >= 0L) {
            (current - base).coerceAtLeast(0L)
        } else null

    private fun stat(read: () -> Long): Long? = runCatching(read).getOrNull()?.takeIf { it >= 0L }

    private fun uidStat(read: () -> Long): Long? = stat(read)

    private fun preloadPolicyLabel(policy: NextTrackPreloadPolicy): String = when (policy) {
        NextTrackPreloadPolicy.OFF -> "关闭"
        NextTrackPreloadPolicy.WIFI_ONLY -> "仅 Wi-Fi"
        NextTrackPreloadPolicy.WIFI_AND_CELLULAR -> "Wi-Fi 与移动网络"
    }

    private data class NetworkSummary(val type: String, val metered: Boolean, val validated: Boolean?)

    private fun currentNetwork(context: Context): NetworkSummary = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
            ?: return@runCatching NetworkSummary("未知", false, null)
        val network = cm.activeNetwork ?: return@runCatching NetworkSummary("无网络", cm.isActiveNetworkMetered, null)
        val caps = cm.getNetworkCapabilities(network)
        val parts = ArrayList<String>()
        if (caps != null) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) parts += "Wi-Fi"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) parts += "移动网络"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) parts += "以太网"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) parts += "VPN"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) parts += "蓝牙"
        }
        val validated = caps?.let { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
        NetworkSummary(parts.joinToString("+").ifBlank { "其他" }, NetworkTrafficPolicy.isMetered(context), validated)
    }.getOrDefault(NetworkSummary("未知", false, null))

    private fun formatTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(ms))

    internal fun formatDuration(ms: Long?): String {
        if (ms == null || ms < 0L) return "未知"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = totalSeconds % 3600L / 60L
        val seconds = totalSeconds % 60L
        return buildString {
            if (hours > 0L) append("${hours} 小时 ")
            if (hours > 0L || minutes > 0L) append("${minutes} 分 ")
            append("${seconds} 秒")
        }
    }
}
