package btm.m.auraplayer.ui

import androidx.compose.ui.unit.dp
import btm.m.auraplayer.ui.navigation.alive.AliveMaterialSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedAliveGlassTest {
    @Test
    fun defaultAliveSettingsMapToLightweightWhiteGlass() {
        val style = sharedAliveGlassStyleFor(AliveMaterialSettings().material())
        assertEquals(10.dp.value, style.blur.value, 0.1f)
        assertEquals(0.64f, style.surfaceAlpha, 0.01f)
        assertEquals(0.42f, style.highlightAlpha, 0.01f)
        assertEquals(0.12f, style.glowAlpha, 0.01f)
        assertTrue(style.enabled)
    }

    @Test
    fun aliveCustomSettingsDriveBlurOpacityHighlightAndGlowTogether() {
        val low = sharedAliveGlassStyleFor(
            AliveMaterialSettings(blur = 0, tint = 50, rim = 50, glow = 0).material(),
        )
        val high = sharedAliveGlassStyleFor(
            AliveMaterialSettings(blur = 200, tint = 180, rim = 200, glow = 300).material(),
        )
        assertTrue(high.blur > low.blur)
        assertTrue(high.surfaceAlpha > low.surfaceAlpha)
        assertTrue(high.highlightAlpha > low.highlightAlpha)
        assertTrue(high.glowAlpha > low.glowAlpha)
        assertEquals(0.32f, low.surfaceAlpha, 0.01f)
        assertEquals(0.21f, low.highlightAlpha, 0.01f)
    }
}
