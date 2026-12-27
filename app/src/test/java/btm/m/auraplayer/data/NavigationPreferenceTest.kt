package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationPreferenceTest {
    @Test fun everySelectableMaterialSurvivesColdStartDecode() {
        // 「流畅材质」曾在读取时被映射回 hyper_os，导致冷启动恢复成 Alive 材质。
        assertEquals("smooth", decodeNavigationPreference("smooth"))
        assertEquals("liquid_glass", decodeNavigationPreference("liquid_glass"))
        assertEquals("hyper_os", decodeNavigationPreference("hyper_os"))
    }

    @Test fun unknownOrMissingPreferenceFallsBackToAlive() {
        assertEquals("hyper_os", decodeNavigationPreference(null))
        assertEquals("hyper_os", decodeNavigationPreference(""))
        assertEquals("hyper_os", decodeNavigationPreference("soft_glass"))
        assertEquals("hyper_os", decodeNavigationPreference("unknown_value"))
    }
}