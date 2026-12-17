package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = CopperPrimaryDark,
    onPrimary = OnCopperDark,
    primaryContainer = CopperContainerDark,
    onPrimaryContainer = OnCopperContainerDark,
    secondary = PatinaSecondaryDark,
    onSecondary = OnPatinaDark,
    secondaryContainer = PatinaContainerDark,
    onSecondaryContainer = OnPatinaContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberDark,
    background = SlateBackgroundDark,
    onBackground = SlateOnSurfaceDark,
    surface = SlateSurfaceDark,
    onSurface = SlateOnSurfaceDark,
    surfaceVariant = SlateSurfaceVariantDark,
    onSurfaceVariant = SlateOnSurfaceVariantDark,
    outline = SlateOutlineDark,
    error = CrimsonErrorDark,
    onError = OnCrimsonErrorDark,
    errorContainer = CrimsonContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = CopperPrimaryLight,
    onPrimary = OnCopperLight,
    primaryContainer = CopperContainerLight,
    onPrimaryContainer = OnCopperContainerLight,
    secondary = PatinaSecondaryLight,
    onSecondary = OnPatinaLight,
    secondaryContainer = PatinaContainerLight,
    onSecondaryContainer = OnPatinaContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = OnAmberLight,
    background = IvoryBackgroundLight,
    onBackground = IvoryOnSurfaceLight,
    surface = IvorySurfaceLight,
    onSurface = IvoryOnSurfaceLight,
    surfaceVariant = IvorySurfaceVariantLight,
    onSurfaceVariant = IvoryOnSurfaceVariantLight,
    outline = IvoryOutlineLight,
    error = CrimsonErrorLight,
    onError = OnCrimsonErrorLight,
    errorContainer = CrimsonContainerLight,
)

@Composable
fun CopperChainTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
