package btm.m.auraplayer.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*

class SongSortSettings(context: Context) {
    private val prefs = context.getSharedPreferences("aura.song.sort", Context.MODE_PRIVATE)
    var order by mutableStateOf(SongSort.fromKey(prefs.getString("order", "default").orEmpty())); private set
    fun update(value: SongSort) { prefs.edit().putString("order", value.key).apply(); order = value }
}

class PlaylistSortSettings internal constructor(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    var revision by mutableIntStateOf(0); private set

    init {
        migrateLegacyReverseState()
    }

    fun orderFor(collectionKey: String): SongSort =
        SongSort.fromKey(prefs.getString(collectionKey, SongSort.DEFAULT.key).orEmpty())

    fun update(collectionKey: String, value: SongSort) {
        val editor = prefs.edit()
        if (value == SongSort.DEFAULT) {
            // 「默认」回到默认展示方向，同时清掉该歌单手动切换过的正/倒序覆盖。
            editor.remove(collectionKey).remove(reverseKey(collectionKey))
        } else {
            editor.putString(collectionKey, value.key)
        }
        editor.apply()
        revision++
    }

    /** 歌单正/倒序状态按歌单记忆；默认展示改为倒序（接口顺序的反向）。 */
    fun reversedFor(collectionKey: String): Boolean =
        prefs.getBoolean(reverseKey(collectionKey), DEFAULT_REVERSED)

    fun updateReversed(collectionKey: String, reversed: Boolean) {
        prefs.edit().apply {
            if (reversed == DEFAULT_REVERSED) remove(reverseKey(collectionKey))
            else putBoolean(reverseKey(collectionKey), reversed)
        }.apply()
        revision++
    }

    private fun migrateLegacyReverseState() {
        if (prefs.getInt(SCHEMA_KEY, 0) >= SCHEMA_CURRENT) return
        // 默认方向切换后清掉旧版本遗留的正/倒序覆盖，让所有歌单统一走新的默认倒序。
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(REVERSE_PREFIX) }.forEach(editor::remove)
        editor.putInt(SCHEMA_KEY, SCHEMA_CURRENT).apply()
    }

    private fun reverseKey(collectionKey: String): String = REVERSE_PREFIX + collectionKey

    companion object {
        internal const val PREFS_NAME = "aura.playlist.sort"
        internal const val SCHEMA_KEY = "playlist_sort_schema"
        internal const val SCHEMA_CURRENT = 3
        internal const val DEFAULT_REVERSED = true
        internal const val REVERSE_PREFIX = "rev|"
    }
}
