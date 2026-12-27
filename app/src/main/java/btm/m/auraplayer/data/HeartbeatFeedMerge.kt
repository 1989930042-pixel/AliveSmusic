// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

/** 心动页「无限加载」的纯合并逻辑（网易云 / QQ / 酷狗三个源共用）。 */
internal object HeartbeatFeedMerge {
    /** 推荐池兜底时每次铺回的歌曲数上限。 */
    const val FALLBACK_TAKE = 20

    /**
     * 把续页结果 [fresh] 并入已展示列表 [seen]：
     * - [fresh] == null：本轮续页完全失败，返回 null，由页面显示「点击重试」；
     * - 有未展示过的新歌：去重后追加到末尾；
     * - 成功但没捞到新歌：把现有列表洗牌取 [FALLBACK_TAKE] 首铺到后面，保证列表永远滑不到底。
     */
    fun append(seen: List<Song>, fresh: List<Song>?): List<Song>? {
        if (fresh == null) return null
        val known = seen.mapTo(HashSet(seen.size)) { it.key }
        val added = fresh.filter { it.key !in known }.distinctBy { it.key }
        return if (added.isNotEmpty()) {
            seen + added
        } else {
            seen + seen.shuffled().take(FALLBACK_TAKE)
        }
    }
}