package btm.m.auraplayer.data

import btm.m.auraplayer.playback.CoverTheme
import btm.m.auraplayer.playback.resolveConfiguredCoverTheme
import org.junit.Assert.assertEquals
import org.junit.Test

class BilibiliApiTest {
    @Test fun urlsAreNormalizedToHttps() {
        assertEquals("https://i0.hdslb.com/a.jpg", BilibiliApi.normalizeHttpUrl("//i0.hdslb.com/a.jpg"))
        assertEquals("https://i0.hdslb.com/a.jpg", BilibiliApi.normalizeHttpUrl("http://i0.hdslb.com/a.jpg"))
        assertEquals("", BilibiliApi.normalizeHttpUrl("  "))
    }

    @Test fun coverUrlUsesSizedWebpOnlyForHdslb() {
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/x.jpg@960w_540h_1c.webp",
            BilibiliApi.bilibiliCoverUrl("//i0.hdslb.com/bfs/archive/x.jpg"),
        )
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/small.jpg@320w_180h_1c.webp",
            BilibiliApi.bilibiliCoverUrl("https://i0.hdslb.com/bfs/archive/small.jpg", width = 320),
        )
        // 已经带尺寸参数或非 hdslb 域名时不重复拼接。
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/x.jpg@100w_100h_1c.webp",
            BilibiliApi.bilibiliCoverUrl("https://i0.hdslb.com/bfs/archive/x.jpg@100w_100h_1c.webp"),
        )
        assertEquals(
            "https://example.com/cover.jpg",
            BilibiliApi.bilibiliCoverUrl("https://example.com/cover.jpg"),
        )
        assertEquals("", BilibiliApi.bilibiliCoverUrl(""))
    }

    @Test fun searchTitleStripsHighlightTagsAndEntities() {
        assertEquals(
            "【翻唱】A & B <Live> \"测试\"",
            BilibiliApi.cleanTitle("<em class=\"keyword\">【翻唱】</em>A &amp; B &lt;Live&gt; &quot;测试&quot;\u200b"),
        )
    }

    @Test fun durationTextParsesSecondsAndClockStrings() {
        assertEquals(95_000L, BilibiliApi.parseDurationText("95"))
        assertEquals(95_000L, BilibiliApi.parseDurationText("1:35"))
        assertEquals(3_723_000L, BilibiliApi.parseDurationText("1:02:03"))
        assertEquals(0L, BilibiliApi.parseDurationText(""))
    }

    @Test fun bilibiliPlaylistPagingUses40PerPage() {
        assertEquals(40, CloudPlaylistPaging.pageSize(PROVIDER_BILIBILI))
        // 45 个收藏：倒序从最后一个整页边界开始（offset=40 → B 站 page=2，返回 41~45），再取 offset=0（page=1，返回 1~40）。
        assertEquals(40, CloudPlaylistPaging.initialOffset(45, provider = PROVIDER_BILIBILI, reversed = true))
        assertEquals(0, CloudPlaylistPaging.initialOffset(40, provider = PROVIDER_BILIBILI, reversed = true))
        assertEquals(40, CloudPlaylistPaging.initialOffset(80, provider = PROVIDER_BILIBILI, reversed = true))
        assertEquals(0, CloudPlaylistPaging.nextReverseOffset(40, provider = PROVIDER_BILIBILI))
        assertEquals(40, CloudPlaylistPaging.nextReverseOffset(80, provider = PROVIDER_BILIBILI))
        assertEquals(0, CloudPlaylistPaging.nextReverseOffset(0, provider = PROVIDER_BILIBILI))
    }

    @Test fun formatDurationMatchesUiConvention() {
        assertEquals("1:35", formatBilibiliDuration(95_000L))
        assertEquals("1:02:03", formatBilibiliDuration(3_723_000L))
        assertEquals("0:00", formatBilibiliDuration(0L))
    }

    @Test fun folderImportParsersHandleLinksIdsAndBvLists() {
        assertEquals(123456L, parseBilibiliFolderId("https://space.bilibili.com/504512495/favlist?fid=123456&ftype=create"))
        assertEquals(98765L, parseBilibiliFolderId("https://www.bilibili.com/medialist/detail/ml98765?spm_id_from=333"))
        assertEquals(555L, parseBilibiliFolderId("555"))
        assertEquals(0L, parseBilibiliFolderId("BV1xx411c7mD"))
        assertEquals(listOf("BV1xx411c7mD"), parseBilibiliBvids("看这个 BV1xx411c7mD 和 BV1xx411c7mD"))
        assertEquals(
            listOf("BV1aa411c7mA", "BV1bb411c7mB"),
            parseBilibiliBvids("https://www.bilibili.com/video/BV1aa411c7mA\nhttps://b23.tv/BV1bb411c7mB"),
        )
    }

    @Test fun cloudVisibleSourcesAlwaysKeepAtLeastOneValidSource() {
        assertEquals(DEFAULT_CLOUD_VISIBLE_SOURCES, normalizeCloudVisibleSources(emptySet()))
        assertEquals(setOf("qq"), normalizeCloudVisibleSources(setOf("qq", "unknown")))
        assertEquals(listOf("netease", "kugou"), normalizeCloudVisibleSources(setOf("kugou", "netease")).toList())
        assertEquals(CLOUD_MUSIC_SOURCES.toSet(), DEFAULT_CLOUD_VISIBLE_SOURCES)
    }

    @Test fun homeBannerTargetCoversLocalCloudAndExtraProviders() {
        assertEquals(HomeBannerTarget.LOCAL, homeBannerTargetFor("local"))
        assertEquals(HomeBannerTarget.NETEASE, homeBannerTargetFor("netease"))
        assertEquals(HomeBannerTarget.QQ, homeBannerTargetFor("qq"))
        assertEquals(HomeBannerTarget.KUGOU, homeBannerTargetFor("kugou"))
        assertEquals(HomeBannerTarget.BILIBILI, homeBannerTargetFor("bilibili"))
        assertEquals(HomeBannerTarget.SODA, homeBannerTargetFor("soda"))
        assertEquals(HomeBannerTarget.BODIAN, homeBannerTargetFor("bodian"))
        assertEquals(HomeBannerTarget.KUWO, homeBannerTargetFor("kuwo"))
        assertEquals(HomeBannerTarget.LOCAL, homeBannerTargetFor("unknown"))
    }

    @Test fun bilibiliAutoCoverOnlyOverridesBilibiliSongsAndRestoresOtherwise() {
        assertEquals(CoverTheme.BILIBILI, resolveConfiguredCoverTheme(CoverTheme.VINYL, true, true))
        assertEquals(CoverTheme.VINYL, resolveConfiguredCoverTheme(CoverTheme.VINYL, false, true))
        assertEquals(CoverTheme.SQUARE, resolveConfiguredCoverTheme(CoverTheme.SQUARE, true, false))
        assertEquals(CoverTheme.BILIBILI, resolveConfiguredCoverTheme(CoverTheme.BILIBILI, false, false))
    }
}