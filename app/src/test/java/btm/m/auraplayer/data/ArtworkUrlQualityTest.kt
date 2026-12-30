package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ArtworkUrlQualityTest {
    @Test
    fun upgradesNeteaseThumbnailParamInPlace() {
        val raw = "https://p1.music.126.net/abc/cover.jpg?param=300y300"
        assertEquals(
            "https://p1.music.126.net/abc/cover.jpg?param=1024y1024",
            highResArtworkUrl(raw),
        )
        assertEquals(
            "https://p2.music.126.net/xyz/artist.jpg?param=512y512",
            highResArtworkUrl("https://p2.music.126.net/xyz/artist.jpg", 512),
        )
        assertEquals(
            "https://p1.music.126.net/a.jpg?foo=1&param=1024y1024",
            highResArtworkUrl("https://p1.music.126.net/a.jpg?foo=1&param=150y150"),
        )
    }

    @Test
    fun upgradesQqBilibiliSodaAndKuwoSizes() {
        assertEquals(
            "https://y.qq.com/music/photo_new/T002R1024x1024M000mid.jpg",
            highResArtworkUrl("https://y.qq.com/music/photo_new/T002R500x500M000mid.jpg"),
        )
        assertEquals(
            "https://y.gtimg.cn/music/photo_new/T002R1024x1024M000mid.jpg",
            highResArtworkUrl("https://y.gtimg.cn/music/photo_new/T002R300x300M000mid.jpg"),
        )
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/a.jpg@1024w_576h_1c.webp",
            highResArtworkUrl("https://i0.hdslb.com/bfs/archive/a.jpg@960w_540h_1c.webp"),
        )
        assertEquals(
            "https://p3.douyinpic.com/img/abc~c5_1024x1024.jpg",
            highResArtworkUrl("https://p3.douyinpic.com/img/abc~c5_375x375.jpg"),
        )
        assertEquals(
            "https://img1.kuwo.cn/star/albumcover/1024/a.jpg",
            highResArtworkUrl("https://img1.kuwo.cn/star/albumcover/500/a.jpg"),
        )
        assertEquals(
            "https://artistpicserver.kuwo.cn/pic.web?corp=kuwo&pictype=1024&size=1024&rid=1",
            highResArtworkUrl("https://artistpicserver.kuwo.cn/pic.web?corp=kuwo&pictype=500&size=500&rid=1"),
        )
    }

    @Test
    fun leavesLocalOrNonImageUrisUntouched() {
        val local = "aura://local-art/123"
        assertSame(local, highResArtworkUrl(local))
        assertSame("", highResArtworkUrl(""))
        assertSame("file:///tmp/a.jpg", highResArtworkUrl("file:///tmp/a.jpg"))
    }
}
