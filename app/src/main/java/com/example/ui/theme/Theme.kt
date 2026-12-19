package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = PureWhite,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = RoyalBlueDark,
    secondary = TealSwitchThumb,
    onSecondary = PureWhite,
    secondaryContainer = SurfacePill,
    onSecondaryContainer = NavyInk,
    tertiary = PaidGreen,
    onTertiary = PureWhite,
    tertiaryContainer = PaidGreenContainer,
    onTertiaryContainer = PaidGreen,
    error = UnpaidRed,
    onError = PureWhite,
    errorContainer = UnpaidRedContainer,
    onErrorContainer = UnpaidRed,
    background = PureWhite,
    onBackground = NavyInk,
    surface = PureWhite,
    onSurface = NavyInk,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = SlateMuted,
    outline = BorderLight,
    outlineVariant = SurfacePill
)

private val DarkColorScheme = darkColorScheme(
    primary = RoyalBlueLight,
    onPrimary = PureWhite,
    primaryContainer = RoyalBlueDark,
    onPrimaryContainer = RoyalBlueContainer,
    secondary = TealSwitchThumb,
    onSecondary = PureWhite,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    tertiary = PaidGreen,
    onTertiary = PureWhite,
    error = UnpaidRed,
    onError = PureWhite,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMuted,
    outline = SlateMuted,
    outlineVariant = DarkSurfaceVariant
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PagoDiarioTheme(
    darkTheme: Boolean = false,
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
