package btm.m.auraplayer.data

import android.content.Context
import android.content.SharedPreferences

/**
 * V3.9.78: 歌单封面记忆（按歌单 collectionKey 持久化「当前排序第一首歌曲封面」）。
 *
 * 卡片在歌曲尚未加载时没有曲目可用，会退回官方封面；点进详情加载后解析出首曲封面，
 * 再返回列表时封面就变了。这里把解析出的首曲封面按歌单记住，卡片优先用它，
 * 保证「排序第一首歌曲封面」在卡片与详情之间固定一致（排序变了会写回新值）。
 */
class PlaylistCoverStore internal constructor(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun coverFor(collectionKey: String): String = prefs.getString(PREFIX + collectionKey, "").orEmpty()

    fun updateCover(collectionKey: String, uri: String) {
        val clean = uri.trim()
        if (clean.isEmpty() || collectionKey.isBlank()) return
        if (prefs.getString(PREFIX + collectionKey, "").orEmpty() == clean) return
        prefs.edit().putString(PREFIX + collectionKey, clean).apply()
    }

    companion object {
        internal const val PREFS_NAME = "aura.playlist.cover"
        internal const val PREFIX = "cover|"
    }
}