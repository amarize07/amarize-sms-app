package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.core.preferences.AppSettings
import com.example.core.preferences.LanguageManager
import com.example.core.preferences.ThemeMode

private val OneUiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AmarizeTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit
) {
    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    val accent = settings.accentPalette
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent.primaryColor(),
            onPrimary = Color.White,
            primaryContainer = accent.containerDarkColor(),
            onPrimaryContainer = Color.White,
            secondary = accent.primaryColor().copy(alpha = 0.85f),
            background = OneUiDarkBg,
            onBackground = OneUiDarkOnSurface,
            surface = OneUiDarkSurface,
            onSurface = OneUiDarkOnSurface,
            surfaceVariant = OneUiDarkSurfaceVariant,
            onSurfaceVariant = OneUiDarkOnSurfaceVariant,
            error = SemanticDanger
        )
    } else {
        lightColorScheme(
            primary = accent.primaryColor(),
            onPrimary = Color.White,
            primaryContainer = accent.containerLightColor(),
            onPrimaryContainer = OneUiLightOnSurface,
            secondary = accent.primaryColor(),
            background = OneUiLightBg,
            onBackground = OneUiLightOnSurface,
            surface = OneUiLightSurface,
            onSurface = OneUiLightOnSurface,
            surfaceVariant = OneUiLightSurfaceVariant,
            onSurfaceVariant = OneUiLightOnSurfaceVariant,
            error = SemanticDanger
        )
    }

    val context = LocalContext.current
    val layoutDirection = remember(settings.language, context) {
        LanguageManager.resolveLayoutDirection(context, settings.language)
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildAmarizeTypography(settings.fontScaleFactor),
            shapes = OneUiShapes,
            content = content
        )
    }
}
