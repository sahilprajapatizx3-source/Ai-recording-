package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CrimsonObsidianColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = TitaniumWhite,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = CrimsonOnContainer,
    secondary = CrimsonBright,
    onSecondary = TitaniumWhite,
    secondaryContainer = ObsidianContainerHigh,
    onSecondaryContainer = TitaniumWhite,
    tertiary = AmberPaused,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TitaniumWhite,
    surface = ObsidianSurface,
    onSurface = TitaniumWhite,
    surfaceVariant = ObsidianContainer,
    onSurfaceVariant = AshSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianContainer,
    surfaceContainerHigh = ObsidianContainerHigh,
    surfaceContainerHighest = ObsidianContainerHighest,
    outline = SteelOutline,
    outlineVariant = SteelOutlineVariant,
    error = CrimsonBright,
    onError = TitaniumWhite
)

private val GameRecorderShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GameRecorderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CrimsonObsidianColorScheme,
        typography = GameRecorderTypography,
        shapes = GameRecorderShapes,
        content = content
    )
}
