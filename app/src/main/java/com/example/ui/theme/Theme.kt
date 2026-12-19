package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ZoyaDarkColorScheme = darkColorScheme(
    primary = ZoyaRose,
    onPrimary = Color(0xFF280617),
    primaryContainer = ZoyaRoseContainer,
    onPrimaryContainer = ZoyaRoseSoft,
    secondary = ZoyaCyan,
    onSecondary = Color(0xFF042224),
    secondaryContainer = ZoyaCyanContainer,
    onSecondaryContainer = ZoyaCyanSoft,
    tertiary = ZoyaGold,
    onTertiary = Color(0xFF2B1B00),
    background = CosmicDeep,
    onBackground = TextPrimary,
    surface = CosmicSurface,
    onSurface = TextPrimary,
    surfaceVariant = CosmicSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = CosmicSurfaceGlass,
    outline = OutlineGlow,
    error = ErrorCoral,
    onError = Color(0xFF2F050B),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFD9DC)
)

private val ZoyaLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    secondary = LightSecondary,
    onSecondary = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText
)

val ZoyaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun ZoyaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ZoyaDarkColorScheme else ZoyaLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ZoyaTypography,
        shapes = ZoyaShapes,
        content = content
    )
}
