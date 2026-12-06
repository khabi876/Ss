package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SchoolLightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = CardWhite,
    primaryContainer = LightBlue,
    onPrimaryContainer = NavyPrimary,
    secondary = NavyPrimary,
    onSecondary = CardWhite,
    secondaryContainer = LightBlue,
    onSecondaryContainer = NavyPrimary,
    tertiary = DiaryTeal,
    onTertiary = CardWhite,
    tertiaryContainer = DiaryTealContainer,
    onTertiaryContainer = NavyPrimary,
    background = AppBackground,
    onBackground = TextPrimary,
    surface = CardWhite,
    onSurface = TextPrimary,
    surfaceVariant = SubtleSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = SoftSurfaceTint,
    surfaceContainer = SubtleSurfaceVariant,
    outline = BorderSlate,
    outlineVariant = BorderSlate,
    error = ErrorRed,
    onError = CardWhite,
    errorContainer = ErrorRedContainer,
    onErrorContainer = ErrorRed
)

private val SchoolShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun SaqibSchoolTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SchoolLightColorScheme,
        typography = SchoolTypography,
        shapes = SchoolShapes,
        content = content
    )
}
