package com.example.focusflow.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B7F74), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEDE8), onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFFB87800), onSecondary = Color.White,
    background = Color(0xFFF6F4EE), onBackground = Color(0xFF14202B),
    surface = Color.White, onSurface = Color(0xFF14202B),
    surfaceVariant = Color(0xFFE6E2D8), onSurfaceVariant = Color(0xFF4A5865),
    error = Color(0xFFB3261E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5FD0BE), onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF0F4F47), onPrimaryContainer = Color(0xFFCDEDE8),
    secondary = Color(0xFFE9A23B), onSecondary = Color(0xFF2A1A00),
    background = Color(0xFF101A22), onBackground = Color(0xFFE8ECEF),
    surface = Color(0xFF182530), onSurface = Color(0xFFE8ECEF),
    surfaceVariant = Color(0xFF263644), onSurfaceVariant = Color(0xFFB4C0CA),
    error = Color(0xFFFFB4AB)
)

// The app's look: teal and amber, rounded corners, and light or dark mode.
// "background" is a colour the user picked; "transparentBackground" lets a chosen picture show through.
@Composable
fun FocusFlowAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    background: Color? = null,
    transparentBackground: Boolean = false,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkColors else LightColors
    val scheme = when {
        transparentBackground -> base.copy(background = Color.Transparent)
        background != null -> base.copy(
            background = background,
            // pick readable text for whatever colour was chosen
            onBackground = if (background.luminance() > 0.5f) Color(0xFF14202B) else Color(0xFFE8ECEF)
        )
        else -> base
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}
