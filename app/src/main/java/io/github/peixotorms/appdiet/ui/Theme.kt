package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Metric
import io.github.peixotorms.appdiet.domain.Tone

/**
 * The app looks like a nutrition label: black on white, thick rules, heavy condensed figures. Color is kept for what
 * it means: a health letter, a macro, a gain or a loss.
 */
@Immutable
data class DietColors(
    val grades: List<Color>,
    val protein: Color,
    val carbs: Color,
    val fat: Color,
    val good: Color,
    val bad: Color,
    val grid: Color,
    val track: Color,
) {
    fun of(grade: Grade) = grades[grade.ordinal]

    fun of(tone: Tone) = when (tone) {
        Tone.GOOD -> of(Grade.A)
        Tone.CAUTION -> of(Grade.C)
        Tone.WARNING -> of(Grade.D)
        Tone.BAD -> of(Grade.E)
        Tone.SEVERE -> of(Grade.F)
    }

    fun of(metric: Metric): Color? = when (metric) {
        Metric.PROTEIN -> protein
        Metric.CARBS -> carbs
        Metric.FAT -> fat
        else -> null
    }
}

private val lightDiet = DietColors(
    grades = listOf(0xFF0B7A3B, 0xFF6FAE2B, 0xFFF7CA1E, 0xFFEA741A, 0xFFC4262B, 0xFF6D1038).map(::Color),
    protein = Color(0xFF257DE0),
    carbs = Color(0xFFF47230),
    fat = Color(0xFF00B894),
    good = Color(0xFF006C3A),
    bad = Color(0xFFB3261E),
    grid = Color(0xFFE4E6E9),
    track = Color(0xFFE4E6E9),
)

private val darkDiet = DietColors(
    grades = listOf(0xFF178A48, 0xFF6FAE2B, 0xFFF7CA1E, 0xFFEA741A, 0xFFD02F34, 0xFF8A2A62).map(::Color),
    protein = Color(0xFF338CED),
    carbs = Color(0xFFE76624),
    fat = Color(0xFF00A888),
    good = Color(0xFF5CCB8A),
    bad = Color(0xFFFF8A80),
    grid = Color(0xFF2C2F34),
    track = Color(0xFF33373D),
)

private val LocalDietColors = staticCompositionLocalOf { lightDiet }

val dietColors: DietColors @Composable get() = LocalDietColors.current

private val Ink = Color(0xFF15181C)
private val Paper = Color(0xFFFFFFFF)

private val lightScheme = lightColorScheme(
    primary = Ink, onPrimary = Paper, primaryContainer = Color(0xFFE4E6E9), onPrimaryContainer = Ink,
    secondary = Ink, onSecondary = Paper, secondaryContainer = Color(0xFFDFE2E6), onSecondaryContainer = Ink,
    tertiary = Ink, onTertiary = Paper, tertiaryContainer = Color(0xFFE4E6E9), onTertiaryContainer = Ink,
    background = Color(0xFFF4F5F6), onBackground = Ink,
    surface = Paper, onSurface = Ink, surfaceVariant = Color(0xFFECEEF0), onSurfaceVariant = Color(0xFF5C636B),
    surfaceTint = Paper, surfaceBright = Paper, surfaceDim = Color(0xFFE4E6E9),
    surfaceContainerLowest = Paper, surfaceContainerLow = Paper, surfaceContainer = Paper,
    surfaceContainerHigh = Paper, surfaceContainerHighest = Color(0xFFECEEF0),
    outline = Color(0xFF858C95), outlineVariant = Color(0xFFD5D9DD),
    error = Color(0xFFB3261E), onError = Paper, errorContainer = Color(0xFFFBE9E7), onErrorContainer = Color(0xFF7A1712),
    inverseSurface = Ink, inverseOnSurface = Paper,
)

private val PaleInk = Color(0xFFEEF0F2)
private val Night = Color(0xFF191B1E)

private val darkScheme = darkColorScheme(
    primary = PaleInk, onPrimary = Ink, primaryContainer = Color(0xFF33373D), onPrimaryContainer = PaleInk,
    secondary = PaleInk, onSecondary = Ink, secondaryContainer = Color(0xFF3A3F46), onSecondaryContainer = PaleInk,
    tertiary = PaleInk, onTertiary = Ink, tertiaryContainer = Color(0xFF33373D), onTertiaryContainer = PaleInk,
    background = Color(0xFF0E0F11), onBackground = PaleInk,
    surface = Night, onSurface = PaleInk, surfaceVariant = Color(0xFF26292D), onSurfaceVariant = Color(0xFFA3AAB2),
    surfaceTint = Night, surfaceBright = Color(0xFF2C2F34), surfaceDim = Color(0xFF0E0F11),
    surfaceContainerLowest = Color(0xFF0E0F11), surfaceContainerLow = Night, surfaceContainer = Night,
    surfaceContainerHigh = Color(0xFF1F2226), surfaceContainerHighest = Color(0xFF2C2F34),
    outline = Color(0xFF7C848D), outlineVariant = Color(0xFF383C42),
    error = Color(0xFFFF8A80), onError = Ink, errorContainer = Color(0xFF4A1C19), onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = PaleInk, inverseOnSurface = Ink,
)

/** Android's own condensed sans, for headings and figures. */
private val Condensed = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Black),
)

private fun figure(size: Int) = TextStyle(
    fontFamily = Condensed, fontWeight = FontWeight.Black, fontSize = size.sp, lineHeight = (size * 1.05).sp, letterSpacing = (-0.01).em,
)

private fun heading(size: Int) = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.25).sp)

private fun body(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.4).sp)

private val typography = Typography(
    displayLarge = figure(60),
    displayMedium = figure(44),
    displaySmall = figure(32),
    headlineLarge = heading(30),
    headlineMedium = heading(26),
    headlineSmall = heading(22),
    titleLarge = heading(22),
    titleMedium = body(16, FontWeight.SemiBold),
    titleSmall = body(14, FontWeight.SemiBold),
    bodyLarge = body(16),
    bodyMedium = body(14),
    bodySmall = body(13),
    labelLarge = body(14, FontWeight.SemiBold),
    labelMedium = body(12, FontWeight.Medium),
    labelSmall = body(12, FontWeight.Medium),
)

@Composable
fun DietTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDietColors provides if (dark) darkDiet else lightDiet) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme else lightScheme,
            typography = typography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(8.dp),
                large = RoundedCornerShape(10.dp), extraLarge = RoundedCornerShape(14.dp),
            ),
            content = content,
        )
    }
}

/** Black or white, whichever reads better on [this]. */
val Color.readable: Color get() = if (luminance() > 0.22f) Ink else Paper
