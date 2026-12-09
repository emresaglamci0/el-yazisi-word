package app.elyazisi.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.elyazisi.R

val LocalPalette = staticCompositionLocalOf { paletteOf(ThemeChoice.LIGHT) }

// Lora ships as one variable font (Google Fonts has no static files); weights come from the wght axis.
private val Lora = FontFamily(
    Font(R.font.lora, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.lora, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private fun typography(serif: Boolean): Typography {
    val base = Typography()
    if (!serif) return base
    fun TextStyle.lora() = copy(fontFamily = Lora)
    return base.copy(
        displayLarge = base.displayLarge.lora(), displayMedium = base.displayMedium.lora(), displaySmall = base.displaySmall.lora(),
        headlineLarge = base.headlineLarge.lora(), headlineMedium = base.headlineMedium.lora(), headlineSmall = base.headlineSmall.lora(),
        titleLarge = base.titleLarge.lora(), titleMedium = base.titleMedium.lora(), titleSmall = base.titleSmall.lora(),
    )
}

@Composable
fun ElYaziTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val p = paletteOf(choice)
    val scheme = lightColorScheme(
        primary = Color(p.primary), onPrimary = Color(p.onPrimary),
        secondary = Color(p.accent), tertiary = Color(p.accent),
        background = Color(p.background), onBackground = Color(p.text),
        surface = Color(p.surface), onSurface = Color(p.text),
        outline = Color(p.border),
    )
    val r = RoundedCornerShape(p.cornerDp.dp)
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography(p.serifHeadings),
            shapes = Shapes(extraSmall = r, small = r, medium = r, large = r, extraLarge = r),
            content = content,
        )
    }
}
