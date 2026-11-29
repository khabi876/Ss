package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SchoolLightColorScheme = lightColorScheme(
    primary = SchoolBluePrimary,
    onPrimary = PureWhite,
    primaryContainer = SchoolBlueSoftContainer,
    onPrimaryContainer = SchoolBlueDark,
    secondary = SchoolBlueAccent,
    onSecondary = PureWhite,
    secondaryContainer = SchoolBlueBorder,
    onSecondaryContainer = SchoolBlueDark,
    tertiary = SchoolBlueAccent,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = TextPrimaryInk,
    surface = PureWhite,
    onSurface = TextPrimaryInk,
    surfaceVariant = SubtleSurfaceVariant,
    onSurfaceVariant = TextSecondaryInk,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftWhiteSurface,
    surfaceContainer = SubtleSurfaceVariant,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = ErrorRed,
    onError = PureWhite,
    errorContainer = ErrorRedContainer,
    onErrorContainer = ErrorRed
)

private val SchoolShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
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
