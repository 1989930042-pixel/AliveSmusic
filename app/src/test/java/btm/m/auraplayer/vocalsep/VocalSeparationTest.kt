package btm.m.auraplayer.vocalsep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocalSeparationTest {
    @Test fun bipolarStrengthMapsToOriginalVocalsAndAccompaniment() {
        val center = mapVocalSepStrength(0.5f)
        assertFalse(center.active)
        assertEquals(1f, center.dryRatio, 0.0001f)

        val pureVocals = mapVocalSepStrength(0f)
        assertEquals(VocalSeparationMode.VOCALS, pureVocals.mode)
        assertTrue(pureVocals.active)
        assertEquals(0f, pureVocals.dryRatio, 0.0001f)

        val halfVocals = mapVocalSepStrength(0.25f)
        assertEquals(VocalSeparationMode.VOCALS, halfVocals.mode)
        assertTrue(halfVocals.active)
        assertEquals(0.5f, halfVocals.dryRatio, 0.0001f)

        val pureAccompaniment = mapVocalSepStrength(1f)
        assertEquals(VocalSeparationMode.ACCOMPANIMENT, pureAccompaniment.mode)
        assertTrue(pureAccompaniment.active)
        assertEquals(0f, pureAccompaniment.dryRatio, 0.0001f)

        val halfAccompaniment = mapVocalSepStrength(0.75f)
        assertEquals(VocalSeparationMode.ACCOMPANIMENT, halfAccompaniment.mode)
        assertTrue(halfAccompaniment.active)
        assertEquals(0.5f, halfAccompaniment.dryRatio, 0.0001f)
    }

    @Test fun centerDeadZoneAndClampProtectPlaybackFromAccidentalSeparation() {
        assertFalse(mapVocalSepStrength(0.49f).active)
        assertFalse(mapVocalSepStrength(0.51f).active)
        assertTrue(mapVocalSepStrength(0.4f).active)
        assertTrue(mapVocalSepStrength(0.6f).active)
        // Out-of-range values clamp to the nearest pure direction.
        val low = mapVocalSepStrength(-2f)
        assertEquals(0f, low.dryRatio, 0f)
        assertEquals(VocalSeparationMode.VOCALS, low.mode)
        val high = mapVocalSepStrength(3f)
        assertEquals(0f, high.dryRatio, 0f)
        assertEquals(VocalSeparationMode.ACCOMPANIMENT, high.mode)
        // Model missing: never enable processing even at an extreme slider position.
        assertFalse(mapVocalSepStrength(1f, available = false).active)
        assertFalse(mapVocalSepStrength(0f, available = false).active)
    }

    @Test fun centerSnapUsesMagneticEntryAndHysteresisExit() {
        // 进入中心附近直接吸附到 0.5 原声直通。
        assertEquals(0.5f, snapVocalSepStrength(0.54f, wasSnapped = false), 0f)
        assertEquals(0.5f, snapVocalSepStrength(0.46f, wasSnapped = false), 0f)
        // 超出进入阈值不吸附。
        assertEquals(0.56f, snapVocalSepStrength(0.56f, wasSnapped = false), 0f)
        assertEquals(0.44f, snapVocalSepStrength(0.44f, wasSnapped = false), 0f)
        // 已吸附后需要离开更远才释放，防止在中心边界抖动。
        assertEquals(0.5f, snapVocalSepStrength(0.56f, wasSnapped = true), 0f)
        assertEquals(0.5f, snapVocalSepStrength(0.43f, wasSnapped = true), 0f)
        assertEquals(0.58f, snapVocalSepStrength(0.58f, wasSnapped = true), 0f)
        assertEquals(0.42f, snapVocalSepStrength(0.42f, wasSnapped = true), 0f)
        // 越界输入夹紧后再判断。
        assertEquals(0f, snapVocalSepStrength(-1f, wasSnapped = false), 0f)
        assertEquals(1f, snapVocalSepStrength(2f, wasSnapped = false), 0f)
    }

    @Test fun mssEngineBuffersLookaheadAndHandlesSilentStreamWithoutInvalidNumbers() {
        val model = ZeroMssModel()
        val engine = MssEngine(model)
        assertEquals(VocalSepBackend.CPU_XNNPACK, engine.backend)
        val block = FloatArray(MssEngine.CHUNK * 2)
        // First chunk only fills the lookahead/window pipeline; no inference is due yet.
        engine.process(block, MssEngine.CHUNK)
        assertEquals(0, model.calls)
        // Once carry + input reach the window length the first 4096-frame block is inferred.
        engine.process(block, MssEngine.CHUNK)
        assertTrue(model.calls >= 1)
        val stems = engine.process(block, MssEngine.CHUNK)
        assertEquals(2, stems.size)
        for (stem in stems) {
            assertEquals(MssEngine.CHUNK * 2, stem.size)
            assertTrue(stem.all { it.isFinite() && it == 0f })
        }
        // State reset clears streaming state without closing the reusable model.
        engine.reset()
        val afterReset = engine.process(FloatArray(32), 16)
        assertEquals(32, afterReset[0].size)
        assertTrue(afterReset[0].all { it == 0f })
        engine.close()
        assertTrue(model.closed)
    }

    private class ZeroMssModel : MssModel {
        override val stateSizes = intArrayOf(8)
        var calls = 0
        var closed = false
        override fun run(spectrumIn: FloatArray, states: Array<FloatArray>, spectrumOut: FloatArray) {
            calls++
            spectrumOut.fill(0f)
            states.forEach { it.fill(0f) }
        }
        override fun close() { closed = true }
    }
}
