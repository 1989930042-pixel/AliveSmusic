package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMotionPolishTest {
    @Test fun homeStaggerOnlyAnimatesFirstFewItemsWithin300ms() {
        assertEquals(0L, homeStaggerDelayMs(0))
        assertEquals(22L, homeStaggerDelayMs(1))
        assertTrue(homeStaggerDelayMs(0) < homeStaggerDelayMs(HOME_STAGGER_MAX_INDEX))
        assertEquals(-1L, homeStaggerDelayMs(HOME_STAGGER_MAX_INDEX + 1))
        assertEquals(-1L, homeStaggerDelayMs(-1))
        // 最后一项延迟 + 单卡动画 = 整体首屏交错时长，必须控制在 300ms 内。
        assertEquals(290L, homeStaggerTotalDurationMs())
        assertTrue(homeStaggerTotalDurationMs() <= 300L)
    }

    @Test fun homeOrderAutoScrollOnlyNearEdgesAndRamped() {
        val height = 1000f
        val zone = 100f
        val maxSpeed = 1000f
        // 屏幕中间不滚动。
        assertEquals(0f, homeEdgeAutoScrollSpeed(500f, height, zone, maxSpeed), 0.001f)
        // 靠近上边缘向上滚（负值），越靠边越快。
        val nearTop = homeEdgeAutoScrollSpeed(10f, height, zone, maxSpeed)
        val atTop = homeEdgeAutoScrollSpeed(0f, height, zone, maxSpeed)
        assertTrue(nearTop < 0f)
        assertTrue(atTop < nearTop)
        // 靠近下边缘向下滚（正值），越靠边越快。
        val nearBottom = homeEdgeAutoScrollSpeed(910f, height, zone, maxSpeed)
        val atBottom = homeEdgeAutoScrollSpeed(1000f, height, zone, maxSpeed)
        assertTrue(nearBottom > 0f)
        assertTrue(atBottom > nearBottom)
        // 非法尺寸不产生滚动。
        assertEquals(0f, homeEdgeAutoScrollSpeed(50f, 0f, zone, maxSpeed), 0.001f)
        assertEquals(0f, homeEdgeAutoScrollSpeed(50f, height, 0f, maxSpeed), 0.001f)
    }
}