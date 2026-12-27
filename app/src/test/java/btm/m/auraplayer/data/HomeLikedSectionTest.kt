package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLikedSectionTest {
    @Test fun likedSectionExistsForAllThreeSources() {
        assertEquals("liked", NETEASE_HOME_SECTION_IDS[1])
        assertEquals("liked", QQ_HOME_SECTION_IDS[1])
        assertEquals("liked", KUGOU_HOME_SECTION_IDS[1])
    }

    @Test fun legacyOrderKeepsUserOrderAndAppendsLikedAtEnd() {
        val legacy = HomeSectionLayoutConfig(order = listOf("charts", "playlists"))
        HomeSectionTarget.entries.forEach { target ->
            val normalized = legacy.normalized(target)
            assertTrue(normalized.order.contains("liked"))
            if (target != HomeSectionTarget.NETEASE) {
                assertTrue(normalized.order.indexOf("charts") < normalized.order.indexOf("liked"))
            }
            assertFalse(normalized.hidden.contains("liked"))
        }
    }

    @Test fun likedCanBeHiddenAndReordered() {
        val custom = HomeSectionLayoutConfig(
            order = listOf("liked", "charts"),
            hidden = setOf("playlists"),
        ).normalized(HomeSectionTarget.KUGOU)
        assertTrue(custom.order.indexOf("liked") < custom.order.indexOf("charts"))
        assertTrue(custom.hidden.contains("playlists"))
    }
}