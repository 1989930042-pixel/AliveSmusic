package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class MixDynamicsTest {
    @Test fun midWindowStructuralHoleIsLiftedGentlyAndTailReturnsToUnity() {
        val dyn = MixDynamics(44100)
        val frames = 44100 * 6
        var midMax = 1.0
        var overallMin = 9.0
        var tail = 1.0
        for (i in 0 until frames) {
            val p = i.toDouble() / frames
            val a = 0.10
            val b = 0.10
            // 结构性缺口：45%–75% 实际混音只有应有能量的 50%（-3 dB）。
            val hole = if (p in 0.45..0.75) 0.5 else 1.0
            val mixed = a * hole
            val make = dyn.next(a, b, mixed, p)
            overallMin = minOf(overallMin, make)
            if (p > 0.58 && p < 0.72) midMax = maxOf(midMax, make)
            if (p > 0.985) tail = make
        }
        assertTrue("mid makeup should lift the hole, got $midMax", midMax > 1.30)
        assertTrue("makeup must stay bounded, got $midMax", midMax <= MixDynamics.MAX_MAKEUP + 1e-6)
        assertTrue("makeup should not duck a pure hole, got $overallMin", overallMin >= 0.99)
        assertEquals(1.0, tail, 0.03)
    }

    @Test fun naturalSongDynamicsAreNotFlattened() {
        val dyn = MixDynamics(44100)
        val frames = 44100 * 6
        var maxMake = 1.0
        var minMake = 1.0
        for (i in 0 until frames) {
            val p = i.toDouble() / frames
            // A 逐渐变轻，B 逐渐变响：真实输出完全等于等功率目标，补偿应保持在 1 附近。
            val a = 0.16 * (1.0 - p).coerceAtLeast(0.05)
            val b = 0.01 + 0.09 * p
            val theta = p * PI * 0.5
            val target = cos(theta) * cos(theta) * a + sin(theta) * sin(theta) * b
            val mixed = target
            val make = dyn.next(a, b, mixed, p)
            if (p in 0.05..0.80) {
                maxMake = maxOf(maxMake, make)
                minMake = minOf(minMake, make)
            }
        }
        assertTrue("natural fade must not be pumped up, got $maxMake", maxMake <= 1.06)
        assertTrue("natural fade must not be ducked, got $minMake", minMake >= 0.94)
    }

    @Test fun quietIntroFollowsItsOwnLevel() {
        val dyn = MixDynamics(44100)
        var maxMake = 1.0
        for (i in 0 until 44100 * 4) {
            val p = i / (44100.0 * 4)
            val a = 0.16
            val b = 0.005
            val theta = p * PI * 0.5
            val target = cos(theta) * cos(theta) * a + sin(theta) * sin(theta) * b
            val make = dyn.next(a, b, target, p)
            maxMake = maxOf(maxMake, make)
        }
        assertTrue("quiet B intro must not be boosted hard, got $maxMake", maxMake <= 1.08)
    }

    @Test fun neverDucksBelowFloorWhenAIsLouderThanQuietIntro() {
        val dyn = MixDynamics(44100)
        var minMake = 9.0
        for (i in 0 until 44100 * 6) {
            val p = i / (44100.0 * 6)
            val a = 0.16
            val b = 0.02
            // 实际输出还保留着 A 的能量，而等功率目标已被偏轻的 B 拉低：旧版会 duck 到 0.86。
            val theta = p * PI * 0.5
            val target = cos(theta) * cos(theta) * a + sin(theta) * sin(theta) * b
            val mixed = maxOf(target, a * cos(theta) * cos(theta))
            val make = dyn.next(a, b, mixed, p, gateProgress = 0.905)
            if (p in 0.02..0.88) minMake = minOf(minMake, make)
        }
        assertTrue("dynamic makeup must not duck audibly, got $minMake", minMake >= MixDynamics.MIN_MAKEUP - 1e-6)
        assertTrue("duck floor must stay near unity", MixDynamics.MIN_MAKEUP >= 0.93)
    }

    @Test fun makeupReturnsToUnityBeforeGateForShortAndLongWindows() {
        for ((windowMs, gateP) in listOf(5_000.0 to 1.0 - 760.0 / 5_000.0, 8_000.0 to 1.0 - 760.0 / 8_000.0, 9_000.0 to 1.0 - 760.0 / 9_000.0)) {
            val dyn = MixDynamics(44100)
            val frames = 44100 * 6
            var atGate = 9.0
            for (i in 0 until frames) {
                val p = i.toDouble() / frames
                // 持续的结构性缺口，补偿会一直顶在较高值；到 gate 前必须回落到 1。
                val make = dyn.next(0.10, 0.10, 0.04, p, gateProgress = gateP)
                if (p >= gateP) atGate = minOf(atGate, make)
            }
            assertEquals("makeup at gate for ${windowMs.toInt()}ms window", 1.0, atGate, 1e-9)
        }
    }
    @Test fun preWindowReferenceHoldsLevelWhenIncomingHeadStaysQuieter() {
        val dyn = MixDynamics(44100)
        val frames = 44100 * 6
        var midMake = 0.0
        var tail = 1.0
        for (i in 0 until frames) {
            val p = i.toDouble() / frames
            val a = 0.16
            val b = 0.02 // B 头部比窗口前 A 低约 9 dB
            val theta = p * PI * 0.5
            val rawMix = cos(theta) * cos(theta) * a + sin(theta) * sin(theta) * b
            val make = dyn.next(a, b, rawMix, p, gateProgress = 1.0 - 760.0 / 6000.0, referenceSq = 0.16)
            if (p in 0.30..0.70) midMake = maxOf(midMake, make)
            if (p > 0.985) tail = make
        }
        assertTrue("anchored transition should lift a quieter head, got $midMake", midMake > 1.25)
        assertTrue("anchored makeup should stay bounded, got $midMake", midMake <= MixDynamics.MAX_MAKEUP + 1e-6)
        assertEquals("makeup must settle back to unity before the gate", 1.0, tail, 0.03)
    }

    @Test fun deepMidWindowHoleCanUseExpandedMakeupThenSettlesBeforeGate() {
        val dyn = MixDynamics(44100)
        val frames = 44100 * 6
        var midMake = 0.0
        var atGate = 1.0
        val gateP = 1.0 - 760.0 / 6000.0
        for (i in 0 until frames) {
            val p = i.toDouble() / frames
            val a = 0.16
            val b = 0.16
            // 中部能量掉到 -11 dB；旧 1.70 上限补不回，新上限应能拉起。
            val rawMix = 0.16 * 0.08
            val make = dyn.next(a, b, rawMix, p, gateProgress = gateP, referenceSq = 0.16)
            if (p in 0.35..0.70) midMake = maxOf(midMake, make)
            if (p >= gateP) atGate = minOf(atGate, make)
        }
        assertTrue("deep hole should now be lifted above the old 1.70 cap, got $midMake", midMake > 1.70)
        assertTrue("makeup must stay bounded, got $midMake", midMake <= MixDynamics.MAX_MAKEUP + 1e-6)
        assertEquals("makeup must still settle to unity at the gate", 1.0, atGate, 1e-9)
    }

}
