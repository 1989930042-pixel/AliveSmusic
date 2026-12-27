package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class EqFusionCurvesTest {
    @Test fun endpointsArePureAAndPureB() {
        val start = EqFusionCurves.gains(0.0)
        assertEquals(1.0, start.aLow, 1e-9)
        assertEquals(1.0, start.aMid, 1e-9)
        assertEquals(1.0, start.aHigh, 1e-9)
        assertEquals(0.0, start.bLow, 1e-9)
        assertEquals(0.0, start.bMid, 1e-9)
        assertEquals(0.0, start.bHigh, 1e-9)

        val end = EqFusionCurves.gains(1.0)
        assertEquals(0.0, end.aLow, 1e-9)
        assertEquals(0.0, end.aMid, 1e-9)
        assertEquals(0.0, end.aHigh, 1e-9)
        assertEquals(1.0, end.bLow, 1e-9)
        assertEquals(1.0, end.bMid, 1e-9)
        assertEquals(1.0, end.bHigh, 1e-9)
    }

    @Test fun eachBandIsEqualPowerComplementary() {
        for (step in 0..100) {
            val p = step / 100.0
            val g = EqFusionCurves.gains(p)
            assertEquals("high power at p=$p", 1.0, g.aHigh * g.aHigh + g.bHigh * g.bHigh, 1e-9)
            assertEquals("mid power at p=$p", 1.0, g.aMid * g.aMid + g.bMid * g.bMid, 1e-9)
            val lowPower = g.aLow * g.aLow + g.bLow * g.bLow
            assertTrue("low power at p=$p should stay close to unity, got $lowPower", lowPower in 0.84..1.0001)
        }
    }

    @Test fun balancedContentHasNoMidWindowStructuralHole() {
        var worstDipDb = 0.0
        for (step in 0..90) {
            val p = step / 100.0
            val g = EqFusionCurves.gains(p)
            // 频段能量均分、A/B 同电平：输出能量应贴近等功率目标。
            val outPower = (g.aLow * g.aLow + g.aMid * g.aMid + g.aHigh * g.aHigh +
                g.bLow * g.bLow + g.bMid * g.bMid + g.bHigh * g.bHigh) / 3.0
            val dipDb = 10.0 * log10(outPower.coerceAtLeast(1e-9))
            if (dipDb < worstDipDb) worstDipDb = dipDb
        }
        assertTrue("worst balanced dip should stay under 1 dB, got $worstDipDb dB", worstDipDb > -1.0)
    }

    @Test fun bIsFullyInBeforeTheGateForFiveToNineSecondWindows() {
        // 5 s 窗口 gate 起点 p≈0.848，8 s 为 0.905，9 s 为 0.916。
        for (gateP in listOf(1.0 - 760.0 / 5_000.0, 1.0 - 760.0 / 8_000.0, 1.0 - 760.0 / 9_000.0)) {
            val g = EqFusionCurves.gains(gateP)
            assertTrue("B low should be ~full at gate p=$gateP, got ${g.bLow}", g.bLow >= 0.999)
            assertTrue("B mid should be full at gate p=$gateP, got ${g.bMid}", g.bMid >= 0.999)
            assertTrue("B high should be full at gate p=$gateP, got ${g.bHigh}", g.bHigh >= 0.999)
            assertTrue("A should be out at gate p=$gateP, got ${g.aLow}/${g.aMid}/${g.aHigh}",
                g.aLow <= 0.01 && g.aMid <= 0.01 && g.aHigh <= 0.01)
        }
    }
}
