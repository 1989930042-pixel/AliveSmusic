package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSearchSettingsTest {
    @Test
    fun lyricSearchPreservesTheOldCloudCategoryAndPersistsOptOut() {
        val previous = AuraSettings.decodeSearchSettingsConfig("""{"defaultCategory":"lyrics"}""")
        assertTrue(previous.searchLyrics)
        assertTrue(SearchCategory.LYRICS in previous.categories(SearchContentScope.LOCAL, "netease"))
        assertTrue(SearchCategory.LYRICS in previous.categories(SearchContentScope.CLOUD, PROVIDER_QQ))

        val disabled = previous.copy(searchLyrics = false)
        val restored = AuraSettings.decodeSearchSettingsConfig(AuraSettings.encodeSearchSettingsConfig(disabled))
        assertEquals(disabled, restored)
        assertEquals(setOf(SearchCategory.ALL, SearchCategory.SONG, SearchCategory.ALBUM, SearchCategory.ARTIST),
            restored.categories(SearchContentScope.LOCAL, "netease").toSet())
        assertEquals(SearchCategory.entries - SearchCategory.LYRICS, restored.categories(SearchContentScope.CLOUD, "netease"))
        assertEquals(restored.categories(SearchContentScope.LOCAL, "netease"), restored.categories(SearchContentScope.CLOUD, PROVIDER_QQ))
    }

    @Test
    fun upgradesExistingQqSearchPreferenceWhileAllowingIndependentSelection() {
        assertEquals("qq", AuraSettings.normalizeCloudSearchSource(null, "qq"))
        assertEquals("all", AuraSettings.normalizeCloudSearchSource(null, "all"))
        assertEquals("all", AuraSettings.normalizeCloudSearchSource("all", "netease"))
        assertEquals("netease", AuraSettings.normalizeCloudSearchSource("netease", "qq"))
        assertEquals("qq", AuraSettings.normalizeCloudSearchSource("qq", "netease"))
        assertEquals("netease", AuraSettings.normalizeCloudSearchSource("unsupported", "qq"))
    }
    @Test
    fun songOnlyCloudSourcesHideUnsupportedFiltersAndLocalScopeIgnoresCloudSource() {
        val config = SearchSettingsConfig()
        for (source in listOf(PROVIDER_SODA, PROVIDER_BODIAN, PROVIDER_KUWO)) {
            assertEquals(listOf(SearchCategory.ALL, SearchCategory.SONG), config.categories(SearchContentScope.CLOUD, source))
        }
        assertEquals(listOf(SearchCategory.ALL, SearchCategory.SONG), config.categories(SearchContentScope.CLOUD, CLOUD_SEARCH_SOURCE_ALL))
        assertEquals(config.categories(SearchContentScope.LOCAL, "netease"), config.categories(SearchContentScope.LOCAL, PROVIDER_BILIBILI))
        assertTrue(SearchCategory.ALBUM in config.categories(SearchContentScope.LOCAL, PROVIDER_BILIBILI))
        assertTrue(SearchCategory.ARTIST in config.categories(SearchContentScope.LOCAL, PROVIDER_BILIBILI))
        assertTrue(SearchCategory.LYRICS in config.categories(SearchContentScope.LOCAL, PROVIDER_BILIBILI))
        assertTrue(SearchCategory.VOICE !in config.categories(SearchContentScope.LOCAL, "netease"))
    }

}
