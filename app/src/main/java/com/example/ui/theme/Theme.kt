package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = LegalNavy,
    onPrimary = OnLegalNavy,
    primaryContainer = LegalNavyContainer,
    onPrimaryContainer = OnLegalNavyContainer,
    secondary = ShieldEmerald,
    onSecondary = OnShieldEmerald,
    secondaryContainer = ShieldEmeraldContainer,
    onSecondaryContainer = OnShieldEmeraldContainer,
    tertiary = CautionAmber,
    onTertiary = OnCautionAmber,
    tertiaryContainer = CautionAmberContainer,
    onTertiaryContainer = OnCautionAmberContainer,
    error = RedFlagCrimson,
    onError = OnRedFlagCrimson,
    errorContainer = RedFlagCrimsonContainer,
    onErrorContainer = OnRedFlagCrimsonContainer,
    background = ParchmentBackground,
    onBackground = InkOnParchment,
    surface = PaperSurface,
    onSurface = InkOnParchment,
    surfaceVariant = WarmLinenSurfaceVariant,
    onSurfaceVariant = SlateMuted,
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkNavyPrimary,
    onPrimary = OnDarkNavyPrimary,
    primaryContainer = DarkNavyContainer,
    onPrimaryContainer = OnDarkNavyContainer,
    secondary = DarkEmerald,
    onSecondary = OnDarkEmerald,
    secondaryContainer = DarkEmeraldContainer,
    onSecondaryContainer = OnDarkEmeraldContainer,
    tertiary = DarkAmber,
    onTertiary = OnDarkAmber,
    tertiaryContainer = DarkAmberContainer,
    onTertiaryContainer = OnDarkAmberContainer,
    error = DarkCrimson,
    onError = OnDarkCrimson,
    errorContainer = DarkCrimsonContainer,
    onErrorContainer = OnDarkCrimsonContainer,
    background = MidnightBackground,
    onBackground = AlabasterOnMidnight,
    surface = MidnightSurface,
    onSurface = AlabasterOnMidnight,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = MidnightMuted,
    outline = MidnightOutline,
    outlineVariant = MidnightOutlineVariant
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FinePrintTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
