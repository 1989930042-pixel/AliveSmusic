// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.content.Context

/**
 * 云端歌单删除墓碑（按音源 + 歌单 id 持久化）。
 *
 * 酷狗/网易云/QQ 删除接口有时返回成功但服务端列表延迟或缓存未刷新的旧数据，
 * 冷启动重新拉取列表会把已删歌单带回。这里在本地同步落盘墓碑，列表刷新时统一过滤；
 * 重新收藏/新建同名歌单时移除对应墓碑。
 */
class DeletedPlaylistStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("aura.deleted.playlists", Context.MODE_PRIVATE)
    private val lock = Any()
    private var cache: MutableSet<String> = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()

    private fun key(provider: String, id: String): String = "${provider.trim().lowercase()}:${id.trim()}"

    fun isDeleted(provider: String, ids: Collection<String>): Boolean {
        if (provider.isBlank()) return false
        val normalized = ids.mapNotNull { it.trim().takeIf(String::isNotEmpty) }
        if (normalized.isEmpty()) return false
        synchronized(lock) {
            return normalized.any { key(provider, it) in cache }
        }
    }

    fun add(provider: String, ids: Collection<String>) {
        if (provider.isBlank()) return
        val keys = ids.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.map { key(provider, it) }
        if (keys.isEmpty()) return
        synchronized(lock) {
            if (cache.addAll(keys)) persistLocked()
        }
    }

    fun remove(provider: String, ids: Collection<String>) {
        if (provider.isBlank()) return
        val keys = ids.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.map { key(provider, it) }
        if (keys.isEmpty()) return
        synchronized(lock) {
            if (cache.removeAll(keys.toSet())) persistLocked()
        }
    }

    private fun persistLocked() {
        // 同步 commit：删除后立刻强杀进程也不能丢墓碑，避免冷启动恢复。
        prefs.edit().putStringSet(KEY, cache.toSet()).commit()
    }

    private companion object {
        const val KEY = "tombstones"
    }
}
