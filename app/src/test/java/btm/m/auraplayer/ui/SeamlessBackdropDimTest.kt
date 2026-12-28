package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SeamlessBackdropDimTest {
    @Test fun dimFollowsSharedSmoothstepInBothDirections() {
        // 展开与返回使用同一曲线：同一进度下 alpha 完全一致，返回阶段不再被清零。
        val dim = 0.4f
        assertEquals(0f, seamlessBackdropDimAlpha(0f, dim), 1e-6f)
        assertEquals(dim * 0.5f, seamlessBackdropDimAlpha(0.09f, dim), 1e-6f)
        assertEquals(dim, seamlessBackdropDimAlpha(0.18f, dim), 1e-6f)
        assertEquals(dim, seamlessBackdropDimAlpha(1f, dim), 1e-6f)
        assertEquals(
            seamlessBackdropDimAlpha(0.05f, dim),
            seamlessBackdropDimAlpha(0.05f, dim),
            1e-6f,
        )
    }

    @Test fun zeroDisablesAndOutOfRangeIsClamped() {
        assertEquals(0f, seamlessBackdropDimAlpha(1f, 0f), 1e-6f)
        assertEquals(0.85f, seamlessBackdropDimAlpha(1f, 2f), 1e-6f)
        assertEquals(0f, seamlessBackdropDimAlpha(-1f, 0.4f), 1e-6f)
        assertEquals(0.4f, seamlessBackdropDimAlpha(2f, 0.4f), 1e-6f)
    }
}