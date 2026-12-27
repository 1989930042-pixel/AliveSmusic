package btm.m.auraplayer.lyrics

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ColorOsLyricPayloadTest {
    @Test fun providerFollowsRuntimePackageNameInsteadOfBuildConfig() {
        val lines = listOf(LyricLine("Hello", null, 1000, 3000, false, null, null, null))
        for (pkg in listOf("btm.m.alivesmusic", "com.apple.android.music", "com.tencent.qqmusic")) {
            val json = ColorOsLyricPayload.build(
                lines = lines,
                name = "Song",
                artist = "Artist",
                songId = "song-key",
                album = "Album",
                generation = 1,
                provider = pkg,
            )
            assertNotNull("provider=$pkg 时应生成 lyricInfo", json)
            assertEquals(pkg, JSONObject(json!!).getString("provider"))
        }
    }
}