package app.gaslk.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class AppThemeModeTest {
    @Test
    fun storageKeysAreStable() {
        assertEquals(AppThemeMode.CLASSIC, AppThemeMode.fromStorage("classic"))
        assertEquals(AppThemeMode.ARCTIC_BLUE, AppThemeMode.fromStorage("arctic_blue"))
        assertEquals(AppThemeMode.ICE_GLASS, AppThemeMode.fromStorage("ice_glass"))
    }

    @Test
    fun unknownOrMissingThemeFallsBackToClassic() {
        assertEquals(AppThemeMode.CLASSIC, AppThemeMode.fromStorage(null))
        assertEquals(AppThemeMode.CLASSIC, AppThemeMode.fromStorage("future_theme"))
    }
}
