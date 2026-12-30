package btm.m.auraplayer.data

import okhttp3.Dns
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class CloudNetworkPolicyTest {
    @Test
    fun identifiesDouyinAndSodaCdnHostsWithoutMatchingOtherPlatforms() {
        assertTrue(isDouyinMediaHost("v26.douyinvod.com"))
        assertTrue(isDouyinMediaHost("music.douyin.com"))
        assertTrue(isDouyinMediaHost("p3-pc-sign.douyinpic.com"))
        assertTrue(isDouyinMediaHost("lf3-cdn-tos.bytecdn.com"))
        assertTrue(isDouyinMediaHost("tos-cn-i-ik7evvg4ik.ibytedtos.com"))
        assertFalse(isDouyinMediaHost("m10.music.126.net"))
        assertFalse(isDouyinMediaHost("dl.stream.qqmusic.qq.com"))
        assertFalse(isDouyinMediaHost("webfs.tx.kugou.com"))
        assertFalse(isDouyinMediaHost("cn-hk-cn-01-01.bilivideo.com"))
    }

    @Test
    fun sodaMediaGetsDouyinRefererOriginAndBrowserUaInsteadOfNeteaseReferer() {
        withMockMediaHost("v26.douyinvod.com") { url ->
            val response = CloudHttpClient.media.newCall(Request.Builder().url(url).build()).execute()
            response.use { assertTrue(it.isSuccessful) }
        }.let { recorded ->
            assertEquals("https://music.douyin.com/", recorded.getHeader("Referer"))
            assertEquals("https://music.douyin.com", recorded.getHeader("Origin"))
            assertTrue(recorded.getHeader("User-Agent").orEmpty().contains("Chrome"))
        }
    }

    @Test
    fun neteaseMediaKeepsNeteaseRefererAndNoCrossPlatformHeaders() {
        withMockMediaHost("m10.music.126.net") { url ->
            val response = CloudHttpClient.media.newCall(Request.Builder().url(url).build()).execute()
            response.use { assertTrue(it.isSuccessful) }
        }.let { recorded ->
            assertEquals("https://music.163.com/", recorded.getHeader("Referer"))
            assertNull(recorded.getHeader("Origin"))
        }
    }

    private fun withMockMediaHost(host: String, call: (String) -> Unit): okhttp3.mockwebserver.RecordedRequest {
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        try {
            server.enqueue(MockResponse().setBody("ok"))
            val localDns = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = listOf(InetAddress.getByName("127.0.0.1"))
            }
            val client = CloudHttpClient.media.newBuilder().dns(localDns).build()
            val url = "http://$host:${server.port}/media.bin"
            val response = client.newCall(Request.Builder().url(url).build()).execute()
            response.use { assertTrue(it.isSuccessful) }
            return server.takeRequest()
        } finally {
            server.shutdown()
        }
    }
}
