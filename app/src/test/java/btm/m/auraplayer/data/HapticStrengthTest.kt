package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticStrengthTest {
    @Test fun preferenceParsingDefaultsToPlatform() {
        assertEquals(HapticStrength.DEFAULT, HapticStrength.fromPreference(null))
        assertEquals(HapticStrength.DEFAULT, HapticStrength.fromPreference("unknown"))
        for (strength in HapticStrength.entries) {
            assertEquals(strength, HapticStrength.fromPreference(strength.preferenceValue))
        }
    }

    @Test fun multipliersMatchTiers() {
        assertEquals(0f, HapticStrength.OFF.multiplier, 0f)
        assertEquals(0.25f, HapticStrength.VERY_LIGHT.multiplier, 0f)
        assertEquals(1f, HapticStrength.DEFAULT.multiplier, 0f)
        assertEquals(2.5f, HapticStrength.VERY_STRONG.multiplier, 0f)
        assertTrue(DEFAULT_HAPTIC_STRENGTH_TENTHS in CUSTOM_HAPTIC_STRENGTH_TENTHS_RANGE)
    }
}
