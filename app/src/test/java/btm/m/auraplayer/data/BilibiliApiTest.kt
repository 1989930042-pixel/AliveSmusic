package btm.m.auraplayer.data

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

    @Test fun bilibiliPlaylistPagingUses20PerPage() {
        assertEquals(20, CloudPlaylistPaging.pageSize(PROVIDER_BILIBILI))
        // 45 个收藏：倒序从最后一个整页边界开始（offset=40 → B 站 page=3），再往前。
        assertEquals(40, CloudPlaylistPaging.initialOffset(45, provider = PROVIDER_BILIBILI, reversed = true))
        assertEquals(20, CloudPlaylistPaging.initialOffset(40, provider = PROVIDER_BILIBILI, reversed = true))
        assertEquals(0, CloudPlaylistPaging.initialOffset(20, provider = PROVIDER_BILIBILI, reversed = true))
        assertEquals(20, CloudPlaylistPaging.nextReverseOffset(40, provider = PROVIDER_BILIBILI))
        assertEquals(0, CloudPlaylistPaging.nextReverseOffset(20, provider = PROVIDER_BILIBILI))
    }

    @Test fun formatDurationMatchesUiConvention() {
        assertEquals("1:35", formatBilibiliDuration(95_000L))
        assertEquals("1:02:03", formatBilibiliDuration(3_723_000L))
        assertEquals("0:00", formatBilibiliDuration(0L))
    }
}