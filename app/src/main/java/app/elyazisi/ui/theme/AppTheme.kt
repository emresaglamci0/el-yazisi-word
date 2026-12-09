package app.elyazisi.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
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
    val dark = choice == ThemeChoice.DARK
    val bg = Color(p.background); val surface = Color(p.surface); val text = Color(p.text)
    val primary = Color(p.primary); val accent = Color(p.accent)
    fun level(a: Float) = text.copy(alpha = a).compositeOver(surface)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = primary, onPrimary = Color(p.onPrimary),
        primaryContainer = lerp(primary, bg, 0.75f), onPrimaryContainer = text,
        secondary = accent, onSecondary = Color(p.background),
        secondaryContainer = accent.copy(alpha = 0.25f).compositeOver(surface), onSecondaryContainer = text,
        tertiary = accent,
        background = bg, onBackground = text,
        surface = surface, onSurface = text,
        surfaceVariant = surface, onSurfaceVariant = text.copy(alpha = 0.7f),
        surfaceContainerLowest = surface, surfaceContainerLow = level(0.04f), surfaceContainer = level(0.06f),
        surfaceContainerHigh = level(0.07f), surfaceContainerHighest = level(0.08f),
        inverseSurface = text, inverseOnSurface = surface, inversePrimary = primary,
        outline = Color(p.border), outlineVariant = Color(p.border),
    )
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as Activity).window
        val c = WindowCompat.getInsetsController(window, view)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
    }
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
