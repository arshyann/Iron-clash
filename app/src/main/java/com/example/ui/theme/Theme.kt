package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val IronClashDarkColorScheme = darkColorScheme(
    primary = MoltenOrange,
    onPrimary = ObsidianBg,
    primaryContainer = SlateCard,
    onPrimaryContainer = TextPrimary,
    secondary = EnergyCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = GunmetalSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = TacticalAmber,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = GunmetalSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    error = AlertCrimson,
    onError = TextPrimary,
    outline = SlateBorder
)

@Composable
fun IronClashTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IronClashDarkColorScheme,
        typography = IronClashTypography,
        content = content
    )
}
