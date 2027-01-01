package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SharpScanColorScheme = darkColorScheme(
    primary = TitaniumWhite,
    onPrimary = ObsidianVoid,
    primaryContainer = CharcoalElevated,
    onPrimaryContainer = TitaniumWhite,
    secondary = TitaniumSilver,
    onSecondary = ObsidianVoid,
    secondaryContainer = GlassSurfacePill,
    onSecondaryContainer = TitaniumWhite,
    tertiary = FocusLockIvory,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TitaniumWhite,
    surface = CharcoalBase,
    onSurface = TitaniumWhite,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = CoolSlate,
    outline = GlassBorder,
    outlineVariant = GlassHairline,
    error = RecordSignalRed,
    onError = TitaniumWhite
)

private val SharpScanShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SharpScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SharpScanColorScheme,
        typography = SharpScanTypography,
        shapes = SharpScanShapes,
        content = content
    )
}
