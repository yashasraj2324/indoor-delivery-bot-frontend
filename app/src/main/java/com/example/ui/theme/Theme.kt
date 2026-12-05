package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = ActionBlue,
    onPrimary = PureWhite,
    primaryContainer = ActionBlueSubtle,
    onPrimaryContainer = ActionBlueHover,
    secondary = Slate700,
    onSecondary = PureWhite,
    secondaryContainer = Slate100,
    onSecondaryContainer = Slate800,
    background = PureWhite,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = SurfaceCanvas,
    onSurfaceVariant = TextSecondary,
    outline = BorderHairline,
    outlineVariant = Slate200,
    error = StatusRed,
    onError = PureWhite,
    errorContainer = StatusRedBg,
    onErrorContainer = OnDangerContainer,

    // The unset M3 defaults are purple-tinted neutrals, which is why cards and sheets rendered
    // lavender. Pin every container surface to the design system's white/slate pair.
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = PureWhite,
    surfaceContainer = PureWhite,
    surfaceContainerHigh = PureWhite,
    surfaceContainerHighest = PureWhite
)

val TechnicalShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.xs),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.md),
    large = RoundedCornerShape(Radius.md),
    extraLarge = RoundedCornerShape(Radius.md)
)

@Composable
fun RobotOperatorTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        shapes = TechnicalShapes,
        content = content
    )
}
