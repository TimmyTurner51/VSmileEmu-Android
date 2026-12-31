package com.vsmileemu.android.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xffffae61), onPrimary = Color(0xff351900),
    primaryContainer = Color(0xff43306c), onPrimaryContainer = Color(0xffeee4ff),
    secondary = Color(0xffc9b5ff), secondaryContainer = Color(0xff533990),
    onSecondaryContainer = Color.White, tertiary = Color(0xff68deb4),
    surface = Color(0xff141123), background = Color(0xff141123),
    surfaceVariant = Color(0xff2a243d), onSurfaceVariant = Color(0xffc7c0da),
    onSurface = Color(0xfffaf7ff), onBackground = Color(0xfffaf7ff),
    outline = Color(0xff9084a9), outlineVariant = Color(0xff3b3450)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xff6034ac), onPrimary = Color.White,
    primaryContainer = Color(0xffebdfff), onPrimaryContainer = Color(0xff241047),
    secondary = Color(0xff704db4), secondaryContainer = Color(0xffe8deff),
    onSecondaryContainer = Color(0xff28174c), tertiary = Color(0xff167456),
    surface = Color(0xfff8f6ff), background = Color(0xfff8f6ff),
    surfaceVariant = Color(0xffeae6f5), onSurfaceVariant = Color(0xff5c5471),
    onSurface = Color(0xff241a3a), onBackground = Color(0xff241a3a),
    outlineVariant = Color(0xffdcd6e9)
)

@Composable
fun VSmileEmulatorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
