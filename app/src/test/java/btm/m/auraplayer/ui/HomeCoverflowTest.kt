// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCoverflowTest {
    @Test fun homeCoverflowStartsFromSecondItemWhenAvailable() {
        assertEquals(0, homeCoverflowInitialIndex(0))
        assertEquals(0, homeCoverflowInitialIndex(1))
        assertEquals(1, homeCoverflowInitialIndex(2))
        assertEquals(1, homeCoverflowInitialIndex(8))
    }

    @Test fun homeCoverflowVisualIsSymmetricAndDeepensWithDistance() {
        val center = homeCoverflowCardVisual(0f)
        assertEquals(0f, center.rotationY, .001f)
        assertEquals(1f, center.scale, .001f)
        assertEquals(1f, center.alpha, .001f)
        assertEquals(0f, center.translationFactor, .001f)

        val left = homeCoverflowCardVisual(-1f)
        val right = homeCoverflowCardVisual(1f)
        assertEquals(-left.rotationY, right.rotationY, .001f)
        assertEquals(left.scale, right.scale, .001f)
        assertEquals(left.alpha, right.alpha, .001f)
        assertEquals(-left.translationFactor, right.translationFactor, .001f)
        assertTrue(left.rotationY > 0f)
        assertTrue(right.rotationY < 0f)
        assertTrue(right.scale < center.scale)
        assertTrue(right.alpha < center.alpha)

        val far = homeCoverflowCardVisual(2.4f)
        assertTrue(far.rotationY < right.rotationY)
        assertTrue(far.scale < right.scale)
        assertTrue(far.alpha < right.alpha)
        // 远侧卡片间距略收敛，叠在近侧卡片后形成更深的景深。
        assertTrue(far.translationFactor < 2.4f)
    }

    @Test fun homeCoverflowFlingTargetPredictsMultiCardAndClampsAtEdges() {
        assertEquals(0, homeCoverflowFlingTarget(startProgress = .1f, velocityProgress = 0f, lastIndex = 5))
        assertEquals(2, homeCoverflowFlingTarget(startProgress = .2f, velocityProgress = 8f, lastIndex = 5))
        assertEquals(1, homeCoverflowFlingTarget(startProgress = 2.2f, velocityProgress = -4f, lastIndex = 5))
        assertEquals(0, homeCoverflowFlingTarget(startProgress = .2f, velocityProgress = -20f, lastIndex = 5))
        assertEquals(5, homeCoverflowFlingTarget(startProgress = 4.8f, velocityProgress = 20f, lastIndex = 5))
        assertEquals(0, homeCoverflowFlingTarget(startProgress = 0f, velocityProgress = 5f, lastIndex = 0))
    }
}