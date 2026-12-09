package app.elyazisi.ui.theme

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals

class PaletteTest {
    @Test fun lightMatchesSpec() = assertEquals(
        Palette(0xFFFAF8F2, 0xFFFFFFFF, 0xFF2F6B4F, 0xFFFAF8F2, 0xFFF2C14E, 0xFF1E2A24, 0xFFE7E3D6, 16, false),
        paletteOf(ThemeChoice.LIGHT),
    )

    @Test fun darkMatchesSpec() = assertEquals(
        Palette(0xFF121A16, 0xFF1C2620, 0xFF7FC8A0, 0xFF0E1612, 0xFFF5CE62, 0xFFECEADF, 0xFF2A362F, 16, false),
        paletteOf(ThemeChoice.DARK),
    )

    @Test fun academicMatchesSpec() = assertEquals(
        Palette(0xFFF3EEE3, 0xFFFBF8F1, 0xFF1F4A3A, 0xFFF3EEE3, 0xFFC9A227, 0xFF22302A, 0xFFD9CFBA, 6, true),
        paletteOf(ThemeChoice.ACADEMIC),
    )

    @Test fun accentIsNotPrimary() =
        ThemeChoice.entries.forEach { assertNotEquals(paletteOf(it).primary, paletteOf(it).accent) }
}
