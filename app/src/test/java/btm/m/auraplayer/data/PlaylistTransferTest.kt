package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTransferTest {
    @Test
    fun parsesNumberedAndDashedLinesIgnoringShareBoilerplateAndLinks() {
        val text = """
            分享某某创建的歌单「夜跑歌单」: https://music.163.com/playlist?id=123456
            1. 晴天 - 周杰伦
            2、夜曲 - 周杰伦 [VIP]
            《稻香》 周杰伦
            • 七里香 - 周杰伦
            https://music.163.com/playlist?id=123456
        """.trimIndent()
        val queries = PlaylistTransfer.parseQueries(text)
        assertEquals(listOf("晴天", "夜曲", "稻香", "七里香"), queries.map { it.title })
        assertEquals("周杰伦", queries.first().artist)
    }

    @Test
    fun deduplicatesSameTrack() {
        val queries = PlaylistTransfer.parseQueries("晴天 - 周杰伦\n晴天 - 周杰伦")
        assertEquals(1, queries.size)
    }

    @Test
    fun recognizesPlaylistLinksForThreeProviders() {
        assertEquals(
            PlaylistShareLink("netease", "98765"),
            PlaylistTransfer.parsePlaylistLink("分享歌单 https://y.music.163.com/m/playlist?id=98765&userid=1"),
        )
        assertEquals(
            PlaylistShareLink("qq", "4567"),
            PlaylistTransfer.parsePlaylistLink("https://y.qq.com/n/ryqq/playlist/4567"),
        )
        assertEquals(
            PlaylistShareLink("kugou", "collection_3_123_4"),
            PlaylistTransfer.parsePlaylistLink("https://www.kugou.com/playlist/collection_3_123_4"),
        )
        assertNull(PlaylistTransfer.parsePlaylistLink("没有链接的纯文本"))
    }

    @Test
    fun exportsNumberedTitleArtistText() {
        val songs = listOf(
            Song(1, "晴天", "周杰伦", "叶惠美", uri = "aura://netease/1", cloud = true),
            Song(2, "夜曲", "周杰伦", "十一月的萧邦", uri = "aura://netease/2", cloud = true),
        )
        val text = PlaylistTransfer.exportText("夜跑", songs)
        assertEquals("# 夜跑\n1. 晴天 - 周杰伦\n2. 夜曲 - 周杰伦\n", text)
        assertEquals(listOf("晴天", "夜曲"), PlaylistTransfer.parseQueries(text).map { it.title })
    }

    @Test
    fun matchScorePrefersExactTitleAndArtist() {
        val query = PlaylistTrackQuery("晴天", "周杰伦")
        val exact = Song(1, "晴天", "周杰伦", "叶惠美", uri = "aura://netease/1", cloud = true)
        val live = Song(2, "晴天 (Live)", "周杰伦", "演唱会", uri = "aura://netease/2", cloud = true)
        val cover = Song(3, "晴天", "某翻唱歌手", "翻唱", uri = "aura://netease/3", cloud = true)
        val unrelated = Song(4, "完全不同的歌", "别人", "x", uri = "aura://netease/4", cloud = true)
        assertTrue(PlaylistTransfer.matchScore(query, exact) > PlaylistTransfer.matchScore(query, live))
        assertTrue(PlaylistTransfer.matchScore(query, live) > PlaylistTransfer.matchScore(query, cover))
        assertTrue(PlaylistTransfer.matchScore(query, cover) > PlaylistTransfer.matchScore(query, unrelated))
        assertTrue(PlaylistTransfer.matchScore(query, exact) >= 30)
    }

    @Test
    fun acceptsReversedArtistTitleLine() {
        val query = PlaylistTrackQuery("周杰伦", "晴天")
        val song = Song(1, "晴天", "周杰伦", "叶惠美", uri = "aura://netease/1", cloud = true)
        assertTrue(PlaylistTransfer.matchScore(query, song) > PlaylistTransfer.matchScore(query, Song(2, "七里香", "周杰伦", "七里香", uri = "aura://netease/2", cloud = true)))
    }
}
