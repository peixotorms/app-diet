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

/** A pale [fill] with [ink] that reads on it, and a stronger [mark] for bars and scales. */
@Immutable
data class Tint(val fill: Color, val ink: Color, val mark: Color)

/**
 * Black, white and soft grays, with one blue for progress. The only other colors are the health letters, which also
 * say better and worse.
 */
@Immutable
data class DietColors(
    val grades: List<Tint>,
    val accent: Color,
    /** The empty part of rings and bars. */
    val track: Color,
    val grid: Color,
    /** The chosen half of a switch, lifted off its gray background. */
    val raised: Color,
) {
    val good get() = of(Grade.A)
    val bad get() = of(Grade.E)

    fun of(grade: Grade) = grades[grade.ordinal]

    fun of(tone: Tone) = when (tone) {
        Tone.GOOD -> of(Grade.A)
        Tone.CAUTION -> of(Grade.C)
        Tone.WARNING -> of(Grade.D)
        Tone.BAD -> of(Grade.E)
    }
}

private fun tint(fill: Long, ink: Long, mark: Long) = Tint(Color(fill), Color(ink), Color(mark))

private val lightDiet = DietColors(
    grades = listOf(
        tint(0xFFE3F6EB, 0xFF0A7038, 0xFF0F9566), tint(0xFFEDF6DD, 0xFF4B7011, 0xFF93C940), tint(0xFFFDF3D3, 0xFF7F5900, 0xFFFFD54A),
        tint(0xFFFEEADC, 0xFFA84A0A, 0xFFF28A45), tint(0xFFFDE6E6, 0xFFBE2A30, 0xFFD83F4B),
    ),
    accent = Color(0xFF0A6CFF),
    track = Color(0xFFEBEBEB),
    grid = Color(0xFFEFEFEF),
    raised = Color(0xFFFFFFFF),
)

private val darkDiet = DietColors(
    grades = listOf(
        tint(0xFF10301F, 0xFF6BDB9B, 0xFF0F9566), tint(0xFF222E12, 0xFFB3DD7C, 0xFF93C940), tint(0xFF342A0B, 0xFFF4CF67, 0xFFFFD54A),
        tint(0xFF3A2212, 0xFFFBAE7D, 0xFFF28A45), tint(0xFF3C191B, 0xFFFF9A9A, 0xFFD83F4B),
    ),
    accent = Color(0xFF5B9BFF),
    track = Color(0xFF2C2C2F),
    grid = Color(0xFF222225),
    raised = Color(0xFF3A3A3E),
)

private val LocalDietColors = staticCompositionLocalOf { lightDiet }

val dietColors: DietColors @Composable get() = LocalDietColors.current

private val Ink = Color(0xFF0D0D0D)
private val White = Color(0xFFFFFFFF)
private val Fill = Color(0xFFF4F4F4)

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
    error = Color(0xFFBE2A30), onError = White, errorContainer = Color(0xFFFDE6E6), onErrorContainer = Color(0xFF8E1D22),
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
    error = Color(0xFFFF9A9A), onError = Ink, errorContainer = Color(0xFF3C191B), onErrorContainer = Color(0xFFFFC9C9),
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
