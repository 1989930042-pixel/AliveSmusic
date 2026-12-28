package btm.m.auraplayer.ui

import android.os.PowerManager
import org.junit.Assert.assertEquals
import org.junit.Test

class AuraDesignSystemTest {
    @Test
    fun blurScaleDropsForPowerSaveThermalsAndSeamlessTransitions() {
        assertEquals(1f, auraBlurScale(false, PowerManager.THERMAL_STATUS_NONE, false), 0.0001f)
        assertEquals(.66f, auraBlurScale(true, PowerManager.THERMAL_STATUS_NONE, false), 0.0001f)
        assertEquals(.68f, auraBlurScale(false, PowerManager.THERMAL_STATUS_MODERATE, false), 0.0001f)
        assertEquals(.55f, auraBlurScale(false, PowerManager.THERMAL_STATUS_SEVERE, false), 0.0001f)
        assertEquals(.55f, auraBlurScale(true, PowerManager.THERMAL_STATUS_SEVERE, false), 0.0001f)
        assertEquals(.76f, auraBlurScale(false, PowerManager.THERMAL_STATUS_NONE, true), 0.0001f)
        assertEquals(.66f * .76f, auraBlurScale(true, PowerManager.THERMAL_STATUS_NONE, true), 0.0001f)
        // 最低档仍保留约一半模糊半径，不把玻璃直接退化为纯色块。
        assertEquals(.5f, auraBlurScale(false, PowerManager.THERMAL_STATUS_SHUTDOWN, true), 0.0001f)
        assertEquals(.5f, auraBlurScale(false, Int.MAX_VALUE, true), 0.0001f)
    }
}
