package com.reminderapp.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.reminderapp.data.repository.ThemeMode
import com.reminderapp.data.repository.ThemePalette

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalIsGlassTheme = staticCompositionLocalOf { false }

/**
 * 🎨 ReminderApp Theme
 * 
 * A calm, intelligent, and premium theme.
 */

@Composable
fun ReminderAppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePalette: ThemePalette = ThemePalette.GLASS,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        themePalette == ThemePalette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColorScheme(themePalette)
        else -> LightColorScheme(themePalette)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides isDark,
        LocalIsGlassTheme provides (themePalette == ThemePalette.GLASS)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = Shapes,
            content = content
        )
    }
}

/** Luminous specular rim border used by Apple Liquid Glass surfaces. */
@Composable
fun glassBorder(width: Dp = 1.dp): BorderStroke {
    val isDark = LocalIsDarkTheme.current
    val brush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f))
        }
    )
    return BorderStroke(width, brush)
}

/** Atmospheric ambient gradient mesh rendered behind screens in Liquid Glass mode. */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isGlass = LocalIsGlassTheme.current
    val isDark = LocalIsDarkTheme.current
    val baseColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        if (isGlass) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val topGlow = if (isDark) Color(0xFF1E4E8C) else Color(0xFF95C8FF)
                val midGlow = if (isDark) Color(0xFF3E2D8C) else Color(0xFFC5B8FF)
                val bottomGlow = if (isDark) Color(0xFF0E4D5E) else Color(0xFF9FE8EE)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow.copy(alpha = if (isDark) 0.38f else 0.48f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.12f),
                        radius = size.maxDimension * 0.55f
                    ),
                    center = Offset(size.width * 0.15f, size.height * 0.12f),
                    radius = size.maxDimension * 0.55f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(midGlow.copy(alpha = if (isDark) 0.32f else 0.42f), Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.38f),
                        radius = size.maxDimension * 0.52f
                    ),
                    center = Offset(size.width * 0.9f, size.height * 0.38f),
                    radius = size.maxDimension * 0.52f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(bottomGlow.copy(alpha = if (isDark) 0.28f else 0.40f), Color.Transparent),
                        center = Offset(size.width * 0.25f, size.height * 0.88f),
                        radius = size.maxDimension * 0.52f
                    ),
                    center = Offset(size.width * 0.25f, size.height * 0.88f),
                    radius = size.maxDimension * 0.52f
                )
            }
        }
        content()
    }
}

/** Status colours that follow light/dark mode (Material's scheme has no "success" slot). */
object StatusColors {
    val completed: Color
        @Composable get() = if (LocalIsDarkTheme.current) AppCompletedDark else AppCompleted
}
