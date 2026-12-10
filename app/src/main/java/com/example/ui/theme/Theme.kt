package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val OffroadDarkColorScheme = darkColorScheme(
    primary = ExpeditionAmber,
    onPrimary = PineObsidian,
    primaryContainer = MossSurface,
    onPrimaryContainer = CreamParchment,
    secondary = SageLeaf,
    onSecondary = PineObsidian,
    secondaryContainer = ForestSlate,
    onSecondaryContainer = CreamParchment,
    tertiary = RiverTeal,
    onTertiary = PineObsidian,
    background = PineObsidian,
    onBackground = CreamParchment,
    surface = ForestSlate,
    onSurface = CreamParchment,
    surfaceVariant = MossSurface,
    onSurfaceVariant = MistSecondary,
    outline = TimberBorder,
    error = BrakeCrimson,
    onError = CreamParchment
)

@Composable
fun OffroadOdysseyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OffroadDarkColorScheme,
        typography = Typography,
        content = content
    )
}
