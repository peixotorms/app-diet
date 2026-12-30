package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Tone

/** A strong [color], and an [ink] that reads on it. */
@Immutable
data class Tint(val color: Color, val ink: Color)

/**
 * Black, white and soft grays, plus two sets of strong colors that are the same in light and dark: one for the health
 * letters, and one for charts, scales and changes, from good to very bad.
 */
@Immutable
data class DietColors(
    /** Blue lines are thin, so on white they need a deeper blue than bars and rings do. */
    val line: Color,
    /** The empty part of rings and bars. */
    val track: Color,
    val grid: Color,
    /** The chosen half of a switch, lifted off its gray background. */
    val raised: Color,
    /** The same meanings for words. On white, letters need deeper shades than bars and rings to be readable. */
    val goodText: Color,
    val neutralText: Color,
    val warningText: Color,
    val badText: Color,
) {
    val good = Tint(Color(0xFF9AE600), Ink)
    val neutral = Tint(Color(0xFF53EAFD), Ink)
    val caution = Tint(Color(0xFFFFDF20), Ink)
    val warning = Tint(Color(0xFFFF8904), Ink)
    val bad = Tint(Color(0xFFFB2C36), White)

    private val grades = listOf(
        Tint(Color(0xFF0E8A4A), White), Tint(Color(0xFF73C82C), Ink), Tint(Color(0xFFFBC707), Ink), Tint(Color(0xFFF47216), Ink), Tint(Color(0xFFEF3120), White),
    )

    fun of(grade: Grade) = grades[grade.ordinal]

    fun of(tone: Tone) = when (tone) {
        Tone.LOW -> neutral
        Tone.GOOD -> good
        Tone.WARNING -> warning
        Tone.BAD -> bad
    }

    fun textOf(tone: Tone) = when (tone) {
        Tone.LOW -> neutralText
        Tone.GOOD -> goodText
        Tone.WARNING -> warningText
        Tone.BAD -> badText
    }
}

private val Ink = Color(0xFF0D0D0D)
private val White = Color(0xFFFFFFFF)
private val Fill = Color(0xFFF4F4F4)

private val lightDiet = DietColors(
    line = Color(0xFF00B8DB), track = Color(0xFFEBEBEB), grid = Color(0xFFEFEFEF), raised = White,
    goodText = Color(0xFF008200), neutralText = Color(0xFF007A99), warningText = Color(0xFFC94100), badText = Color(0xFFE7000B),
)
private val darkDiet = DietColors(
    line = Color(0xFF53EAFD), track = Color(0xFF2C2C2F), grid = Color(0xFF222225), raised = Color(0xFF3A3A3E),
    goodText = Color(0xFF9AE600), neutralText = Color(0xFF53EAFD), warningText = Color(0xFFFF8904), badText = Color(0xFFFF6467),
)

private val LocalDietColors = staticCompositionLocalOf { lightDiet }

val dietColors: DietColors @Composable get() = LocalDietColors.current

private val lightScheme = lightColorScheme(
    primary = Ink, onPrimary = White, primaryContainer = Fill, onPrimaryContainer = Ink,
    secondary = Ink, onSecondary = White, secondaryContainer = Fill, onSecondaryContainer = Ink,
    tertiary = Ink, onTertiary = White, tertiaryContainer = Fill, onTertiaryContainer = Ink,
    background = White, onBackground = Ink,
    surface = White, onSurface = Ink, surfaceVariant = Fill, onSurfaceVariant = Color(0xFF6B6B6B),
    surfaceTint = White, surfaceBright = White, surfaceDim = Fill,
    surfaceContainerLowest = White, surfaceContainerLow = White, surfaceContainer = Color(0xFFF7F7F7),
    surfaceContainerHigh = White, surfaceContainerHighest = Fill,
    outline = Color(0xFF8E8E93), outlineVariant = Color(0xFFEAEAEA),
    error = Color(0xFFE7000B), onError = White, errorContainer = Color(0xFFFFE2E2), onErrorContainer = Color(0xFF9F0712),
    inverseSurface = Ink, inverseOnSurface = White,
)

private val PaleInk = Color(0xFFF2F2F2)
private val Night = Color(0xFF0B0B0C)
private val NightSheet = Color(0xFF18181A)
private val NightFill = Color(0xFF232326)

private val darkScheme = darkColorScheme(
    primary = PaleInk, onPrimary = Ink, primaryContainer = NightFill, onPrimaryContainer = PaleInk,
    secondary = PaleInk, onSecondary = Ink, secondaryContainer = NightFill, onSecondaryContainer = PaleInk,
    tertiary = PaleInk, onTertiary = Ink, tertiaryContainer = NightFill, onTertiaryContainer = PaleInk,
    background = Night, onBackground = PaleInk,
    surface = Night, onSurface = PaleInk, surfaceVariant = NightFill, onSurfaceVariant = Color(0xFFA1A1A6),
    surfaceTint = Night, surfaceBright = NightFill, surfaceDim = Night,
    surfaceContainerLowest = Night, surfaceContainerLow = NightSheet, surfaceContainer = NightSheet,
    surfaceContainerHigh = NightSheet, surfaceContainerHighest = NightFill,
    outline = Color(0xFF7C7C82), outlineVariant = Color(0xFF29292C),
    error = Color(0xFFFF6467), onError = Ink, errorContainer = Color(0xFF4F0B11), onErrorContainer = Color(0xFFFFD9D9),
    inverseSurface = PaleInk, inverseOnSurface = Ink,
)

@OptIn(ExperimentalTextApi::class)
private fun geist(weight: FontWeight) =
    Font(R.font.geist, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Geist = FontFamily(geist(FontWeight.Normal), geist(FontWeight.Medium), geist(FontWeight.SemiBold))

private fun style(size: Int, weight: FontWeight, line: Double, tracking: Double = 0.0) = TextStyle(
    fontFamily = Geist, fontWeight = weight, fontSize = size.sp, lineHeight = (size * line).sp, letterSpacing = tracking.em,
)

private val typography = Typography(
    displayLarge = style(60, FontWeight.SemiBold, 1.05, -0.045),
    displayMedium = style(44, FontWeight.SemiBold, 1.1, -0.04),
    displaySmall = style(32, FontWeight.SemiBold, 1.15, -0.03),
    headlineLarge = style(30, FontWeight.SemiBold, 1.15, -0.03),
    headlineMedium = style(26, FontWeight.SemiBold, 1.2, -0.025),
    headlineSmall = style(22, FontWeight.SemiBold, 1.25, -0.02),
    titleLarge = style(19, FontWeight.SemiBold, 1.3, -0.015),
    titleMedium = style(16, FontWeight.Medium, 1.35, -0.005),
    titleSmall = style(14, FontWeight.Medium, 1.4),
    bodyLarge = style(16, FontWeight.Normal, 1.45),
    bodyMedium = style(14, FontWeight.Normal, 1.45),
    bodySmall = style(13, FontWeight.Normal, 1.4),
    labelLarge = style(15, FontWeight.Medium, 1.35),
    labelMedium = style(13, FontWeight.Medium, 1.35),
    labelSmall = style(12, FontWeight.Medium, 1.35),
)

@Composable
fun DietTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDietColors provides if (dark) darkDiet else lightDiet) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme else lightScheme,
            typography = typography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
            ),
            content = content,
        )
    }
}
