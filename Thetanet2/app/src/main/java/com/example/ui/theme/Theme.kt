package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val ElegantDarkColorScheme = darkColorScheme(
    primary = ElegantDarkPrimary,
    onPrimary = ElegantDarkOnPrimary,
    primaryContainer = ElegantDarkSurfaceVariant,
    onPrimaryContainer = ElegantDarkPrimary,
    secondary = ElegantDarkSecondary,
    onSecondary = ElegantDarkSurface,
    tertiary = ElegantDarkTertiary,
    onTertiary = ElegantDarkOnTertiary,
    background = ElegantDarkBg,
    onBackground = ElegantDarkOnBackground,
    surface = ElegantDarkSurface,
    onSurface = ElegantDarkOnSurface,
    surfaceVariant = ElegantDarkSurfaceVariant,
    onSurfaceVariant = ElegantDarkSecondary,
    error = ElegantDarkError,
    onError = ElegantDarkOnError,
    errorContainer = ElegantDarkErrorContainer,
    onErrorContainer = ElegantDarkOnErrorContainer,
    outline = ElegantDarkOutline,
    outlineVariant = ElegantDarkOutlineVariant
)

private val ElegantLightColorScheme = lightColorScheme(
    primary = ElegantLightPrimary,
    onPrimary = ElegantLightOnPrimary,
    primaryContainer = ElegantLightSurfaceVariant,
    onPrimaryContainer = ElegantLightPrimary,
    secondary = ElegantLightSecondary,
    onSecondary = ElegantLightSurface,
    tertiary = ElegantLightTertiary,
    onTertiary = ElegantLightOnTertiary,
    background = ElegantLightBg,
    onBackground = ElegantLightOnBackground,
    surface = ElegantLightSurface,
    onSurface = ElegantLightOnSurface,
    surfaceVariant = ElegantLightSurfaceVariant,
    onSurfaceVariant = ElegantLightSecondary,
    error = ElegantLightError,
    onError = ElegantLightOnError,
    errorContainer = ElegantLightErrorContainer,
    onErrorContainer = ElegantLightOnErrorContainer,
    outline = ElegantLightOutline,
    outlineVariant = ElegantLightOutlineVariant
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force Dark Theme by default but allow toggle
  dynamicColor: Boolean = false, // Disable dynamic color to enforce customized colors exactly
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) ElegantDarkColorScheme else ElegantLightColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
