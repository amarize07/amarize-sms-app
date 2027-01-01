package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.core.preferences.AppAccentPalette

// One UI 6 Light Surfaces
val OneUiLightBg = Color(0xFFF2F4F8)
val OneUiLightSurface = Color(0xFFFFFFFF)
val OneUiLightSurfaceVariant = Color(0xFFE8EDF5)
val OneUiLightOnSurface = Color(0xFF121417)
val OneUiLightOnSurfaceVariant = Color(0xFF5E6572)

// One UI 6 Dark Surfaces
val OneUiDarkBg = Color(0xFF0A0C10)
val OneUiDarkSurface = Color(0xFF171A21)
val OneUiDarkSurfaceVariant = Color(0xFF242934)
val OneUiDarkOnSurface = Color(0xFFF3F5F8)
val OneUiDarkOnSurfaceVariant = Color(0xFFA0A8B8)

val SemanticDanger = Color(0xFFE53935)
val SemanticWarning = Color(0xFFF59E0B)
val SemanticSuccess = Color(0xFF10B981)
val SyncSweepBlue = Color(0xFF1B6EF3)
val SyncSweepBlueHighlight = Color(0xFF4B8DF7)
val SyncSweepSheen = Color(0xFF9AC4FF)

fun AppAccentPalette.primaryColor(): Color = when (this) {
    AppAccentPalette.ONE_UI_BLUE -> Color(0xFF1B6EF3)
    AppAccentPalette.EMERALD -> Color(0xFF009E73)
    AppAccentPalette.VIOLET -> Color(0xFF6C5CE7)
    AppAccentPalette.CORAL -> Color(0xFFE85D3F)
    AppAccentPalette.AMBER -> Color(0xFFD97706)
    AppAccentPalette.CRIMSON -> Color(0xFFD6336C)
}

fun AppAccentPalette.containerLightColor(): Color = when (this) {
    AppAccentPalette.ONE_UI_BLUE -> Color(0xFFD9E6FF)
    AppAccentPalette.EMERALD -> Color(0xFFD0F4E8)
    AppAccentPalette.VIOLET -> Color(0xFFE5E0FF)
    AppAccentPalette.CORAL -> Color(0xFFFFDFD7)
    AppAccentPalette.AMBER -> Color(0xFFFEF0C7)
    AppAccentPalette.CRIMSON -> Color(0xFFFFDCE8)
}

fun AppAccentPalette.containerDarkColor(): Color = when (this) {
    AppAccentPalette.ONE_UI_BLUE -> Color(0xFF133A7C)
    AppAccentPalette.EMERALD -> Color(0xFF084B37)
    AppAccentPalette.VIOLET -> Color(0xFF342A73)
    AppAccentPalette.CORAL -> Color(0xFF6E2414)
    AppAccentPalette.AMBER -> Color(0xFF663806)
    AppAccentPalette.CRIMSON -> Color(0xFF691834)
}
