package btm.m.auraplayer.data

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistSortSettingsTest {
    private val key = "cloud:qq:42"

    @Test
    fun defaultSelectionResetsToDefaultReverseAndClearsSortTogether() {
        val prefs = MemorySharedPreferences(
            mapOf(
                PlaylistSortSettings.SCHEMA_KEY to PlaylistSortSettings.SCHEMA_CURRENT,
                key to SongSort.ARTIST.key,
                PlaylistSortSettings.REVERSE_PREFIX + key to false,
            )
        )
        val settings = PlaylistSortSettings(prefs)
        assertFalse(settings.reversedFor(key))
        val before = settings.revision

        settings.update(key, SongSort.DEFAULT)

        assertEquals(SongSort.DEFAULT, settings.orderFor(key))
        assertTrue(settings.reversedFor(key))
        assertEquals(before + 1, settings.revision)
        assertFalse(prefs.contains(PlaylistSortSettings.REVERSE_PREFIX + key))
    }

    @Test
    fun legacyReverseFlagsAreClearedOnceWithoutDroppingSortChoice() {
        val prefs = MemorySharedPreferences(
            mapOf(
                key to SongSort.TITLE_ASC.key,
                PlaylistSortSettings.REVERSE_PREFIX + "cloud:daily" to false,
                PlaylistSortSettings.REVERSE_PREFIX + key to false,
            )
        )
        val settings = PlaylistSortSettings(prefs)

        assertEquals(SongSort.TITLE_ASC, settings.orderFor(key))
        assertTrue(settings.reversedFor(key))
        assertTrue(settings.reversedFor("cloud:daily"))

        settings.updateReversed(key, false)
        val reloaded = PlaylistSortSettings(prefs)
        assertFalse(reloaded.reversedFor(key))

        settings.updateReversed(key, true)
        assertTrue(PlaylistSortSettings(prefs).reversedFor(key))
    }

    @Test
    fun nonDefaultSortKeepsExplicitReverseWhileDefaultResetsIt() {
        val prefs = MemorySharedPreferences(
            mapOf(
                PlaylistSortSettings.SCHEMA_KEY to PlaylistSortSettings.SCHEMA_CURRENT,
                PlaylistSortSettings.REVERSE_PREFIX + key to false,
            )
        )
        val settings = PlaylistSortSettings(prefs)

        settings.update(key, SongSort.TITLE_DESC)
        assertFalse(settings.reversedFor(key))

        settings.update(key, SongSort.DEFAULT)
        assertTrue(settings.reversedFor(key))
    }

    private class MemorySharedPreferences(initial: Map<String, Any>) : SharedPreferences {
        private val values = initial.toMutableMap()

        override fun getAll(): MutableMap<String, *> = values.toMutableMap()

        override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (values[key] as? Set<*>)?.mapNotNull { it as? String }?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue

        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue

        override fun contains(key: String?): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor = Editor()

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private inner class Editor : SharedPreferences.Editor {
            private val pending = values.toMutableMap()

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) {
                    if (value == null) pending.remove(key) else pending[key] = value
                }
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) {
                    if (values == null) pending.remove(key) else pending[key] = values.toSet()
                }
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending.remove(key)
            }

            override fun clear(): SharedPreferences.Editor = apply { pending.clear() }

            override fun commit(): Boolean {
                values.clear()
                values.putAll(pending)
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }
}