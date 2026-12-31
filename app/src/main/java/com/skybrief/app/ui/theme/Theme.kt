package com.skybrief.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0D62C9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8E7FF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = Color(0xFF4F6076),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E4FB),
    onSecondaryContainer = Color(0xFF0B1D30),
    tertiary = Color(0xFF964900),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC4),
    onTertiaryContainer = Color(0xFF311300),
    background = Color(0xFFF6F9FE),
    onBackground = Color(0xFF171C22),
    surface = Color(0xFFF6F9FE),
    onSurface = Color(0xFF171C22),
    surfaceVariant = Color(0xFFE1E8F3),
    onSurfaceVariant = Color(0xFF424A56),
    outline = Color(0xFF727B88),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA8C8FF),
    onPrimary = Color(0xFF003063),
    primaryContainer = Color(0xFF00468C),
    onPrimaryContainer = Color(0xFFD8E7FF),
    secondary = Color(0xFFB7C8E0),
    onSecondary = Color(0xFF213245),
    secondaryContainer = Color(0xFF38485D),
    onSecondaryContainer = Color(0xFFD4E4FB),
    tertiary = Color(0xFFFFB783),
    onTertiary = Color(0xFF512400),
    tertiaryContainer = Color(0xFF733500),
    onTertiaryContainer = Color(0xFFFFDCC4),
    background = Color(0xFF0F141A),
    onBackground = Color(0xFFE0E5EE),
    surface = Color(0xFF0F141A),
    onSurface = Color(0xFFE0E5EE),
    surfaceVariant = Color(0xFF242C37),
    onSurfaceVariant = Color(0xFFC2CAD6),
    outline = Color(0xFF8C94A1),
)

@Composable
fun SkyBriefTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content,
    )
}
