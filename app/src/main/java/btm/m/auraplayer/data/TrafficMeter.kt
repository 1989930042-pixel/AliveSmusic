// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import okhttp3.Call
import okhttp3.EventListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 轻量的进程内 HTTP 流量分类埋点（只统计 OkHttp 事件回调里真实读完/写完的正文字节）。
 *
 * 仅用于流量报告与诊断，不包装/缓存响应体，因此不会改变播放数据源的读取时机、背压或内存占用。
 */
object TrafficMeter {
    const val CATEGORY_API = "api_http"
    const val CATEGORY_MEDIA = "media_http"

    private data class Counter(val rx: AtomicLong = AtomicLong(), val tx: AtomicLong = AtomicLong())

    private val counters = ConcurrentHashMap<String, Counter>()

    private fun counter(category: String): Counter = counters.getOrPut(category) { Counter() }

    fun recordRx(category: String, bytes: Long) {
        if (bytes > 0L) counter(category).rx.addAndGet(bytes)
    }

    fun recordTx(category: String, bytes: Long) {
        if (bytes > 0L) counter(category).tx.addAndGet(bytes)
    }

    fun rx(category: String): Long = counters[category]?.rx?.get() ?: 0L

    fun tx(category: String): Long = counters[category]?.tx?.get() ?: 0L

    /** 有序的分类快照：分类名 → (接收字节, 发送字节)。 */
    fun snapshot(): Map<String, Pair<Long, Long>> =
        counters.entries.sortedBy { it.key }.associate { it.key to (it.value.rx.get() to it.value.tx.get()) }

    fun reset() {
        counters.clear()
    }

    /** 按 OkHttp 客户端类别记录正文收发字节；回调在 IO 线程触发，不阻塞请求。 */
    fun listener(category: String): EventListener = object : EventListener() {
        override fun requestBodyEnd(call: Call, byteCount: Long) {
            recordTx(category, byteCount)
        }

        override fun responseBodyEnd(call: Call, byteCount: Long) {
            recordRx(category, byteCount)
        }
    }

    fun formatLines(): List<String> {
        val snap = snapshot()
        if (snap.isEmpty()) return listOf("分功能 HTTP 正文（本次进程，OkHttp 埋点）: 暂无记录")
        val out = ArrayList<String>(snap.size + 1)
        var totalRx = 0L
        var totalTx = 0L
        for ((category, pair) in snap) {
            totalRx += pair.first
            totalTx += pair.second
            out += "  ${categoryLabel(category)}: 接收 ${bytes(pair.first)} · 发送 ${bytes(pair.second)}"
        }
        out.add(0, "分功能 HTTP 正文（本次进程，OkHttp 埋点）: 合计 接收 ${bytes(totalRx)} · 发送 ${bytes(totalTx)}")
        return out
    }

    private fun categoryLabel(category: String): String = when (category) {
        CATEGORY_API -> "接口 JSON（CloudHttpClient.api）"
        CATEGORY_MEDIA -> "媒体/封面/探测/音频流（CloudHttpClient.media）"
        else -> category
    }

    private fun bytes(v: Long): String = when {
        v >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.2f MB (%d B)", v / 1048576.0, v)
        v >= 1024L -> String.format(java.util.Locale.ROOT, "%.1f KB (%d B)", v / 1024.0, v)
        else -> "$v B"
    }
}