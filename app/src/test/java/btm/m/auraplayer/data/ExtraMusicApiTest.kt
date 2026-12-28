package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraMusicApiTest {
    @Test fun cloudSourcesIncludeSodaBodianKuwoInOrder() {
        assertEquals(
            listOf("netease", "qq", "kugou", "bilibili", "soda", "bodian", "kuwo"),
            CLOUD_MUSIC_SOURCES,
        )
        assertEquals(CLOUD_MUSIC_SOURCES.toSet(), DEFAULT_CLOUD_VISIBLE_SOURCES)
        assertTrue("soda" in homeContentSources && "bodian" in homeContentSources && "kuwo" in homeContentSources)
        assertTrue(isExtraMusicProvider("soda") && isExtraMusicProvider("bodian") && isExtraMusicProvider("kuwo"))
    }

    @Test fun visibleSourcesRoundTripAndRejectUnknown() {
        val selected = setOf("netease", "soda", "kuwo", "unknown")
        assertEquals(listOf("netease", "soda", "kuwo"), normalizeCloudVisibleSources(selected).toList())
        assertEquals(DEFAULT_CLOUD_VISIBLE_SOURCES, normalizeCloudVisibleSources(emptySet()))
    }

    @Test fun searchSourceNormalizationSupportsExtraProviders() {
        assertEquals("soda", AuraSettings.normalizeCloudSearchSource("soda", "netease"))
        assertEquals("bodian", AuraSettings.normalizeCloudSearchSource(null, "bodian"))
        assertEquals("kuwo", AuraSettings.normalizeCloudSearchSource("kuwo", null))
        assertEquals("netease", AuraSettings.normalizeCloudSearchSource("unknown", null))
    }

    @Test fun extraPlaylistPagingUsesSourceSpecificSizes() {
        assertEquals(200, CloudPlaylistPaging.pageSize(PROVIDER_SODA))
        assertEquals(30, CloudPlaylistPaging.pageSize(PROVIDER_BODIAN))
        assertEquals(30, CloudPlaylistPaging.pageSize(PROVIDER_KUWO))
    }

    @Test fun songKeysKeepExtraProvidersIsolated() {
        val soda = Song(1, "a", "b", "", uri = "aura://soda/7654496187366426641", cloud = true, provider = PROVIDER_SODA)
        val bodian = Song(1, "a", "b", "", uri = "aura://bodian/228908", cloud = true, provider = PROVIDER_BODIAN)
        val kuwo = Song(1, "a", "b", "", uri = "aura://kuwo/228908", cloud = true, provider = PROVIDER_KUWO)
        assertEquals("cloud:soda:7654496187366426641", soda.key)
        assertEquals("cloud:bodian:228908", bodian.key)
        assertEquals("cloud:kuwo:228908", kuwo.key)
        assertEquals(3, setOf(soda.key, bodian.key, kuwo.key).size)
    }

    @Test fun lrcBuilderFormatsMilliseconds() {
        val lrc = ExtraMusicApi.extraLrcFromLines(listOf(
            Triple(62_340L, 65_000L, "第二行"),
            Triple(0L, 2_000L, "第一行"),
        ))
        assertEquals("[00:00.00]第一行\n[01:02.34]第二行\n", lrc)
    }
}
