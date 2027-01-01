package com.example.core.preferences

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

object LanguageManager {
    private const val PREFS_NAME = "amarize_locale_prefs"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_ACCENT_PALETTE = "app_accent_palette"
    private const val KEY_FONT_SCALE = "app_font_scale"
    private const val KEY_FONT_SCALE_FACTOR = "app_font_scale_factor"

    fun saveLanguageSync(context: Context, language: AppLanguage) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.name)
            .commit()
    }

    fun getLanguageSync(context: Context): AppLanguage {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, AppLanguage.SYSTEM.name)
        return AppLanguage.entries.firstOrNull { it.name == raw } ?: AppLanguage.SYSTEM
    }

    fun saveAppearanceSync(context: Context, settings: AppSettings) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, settings.language.name)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_ACCENT_PALETTE, settings.accentPalette.key)
            .putString(KEY_FONT_SCALE, settings.fontScale.key)
            .putFloat(KEY_FONT_SCALE_FACTOR, settings.fontScaleFactor.coerceIn(0.85f, 1.45f))
            .apply()
    }

    fun getCachedAppearanceSettingsSync(context: Context): AppSettings {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val langRaw = prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.name)
        val themeRaw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val accentRaw = prefs.getString(KEY_ACCENT_PALETTE, AppAccentPalette.ONE_UI_BLUE.key)
        val fontRaw = prefs.getString(KEY_FONT_SCALE, FontScalePreset.NORMAL.key)
        val preset = FontScalePreset.entries.firstOrNull { it.key == fontRaw } ?: FontScalePreset.NORMAL
        val factor = if (prefs.contains(KEY_FONT_SCALE_FACTOR)) {
            prefs.getFloat(KEY_FONT_SCALE_FACTOR, preset.scale).coerceIn(0.85f, 1.45f)
        } else {
            preset.scale
        }
        return AppSettings(
            language = AppLanguage.entries.firstOrNull { it.name == langRaw } ?: AppLanguage.SYSTEM,
            themeMode = ThemeMode.entries.firstOrNull { it.name == themeRaw } ?: ThemeMode.SYSTEM,
            accentPalette = AppAccentPalette.entries.firstOrNull { it.key == accentRaw } ?: AppAccentPalette.ONE_UI_BLUE,
            fontScale = preset,
            fontScaleFactor = factor
        )
    }

    fun wrapContext(base: Context, language: AppLanguage): Context {
        val locale = when (language) {
            AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
            AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
            AppLanguage.SYSTEM -> return base
        }
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun resolveLayoutDirection(context: Context, language: AppLanguage): LayoutDirection {
        return when (language) {
            AppLanguage.ARABIC -> LayoutDirection.Rtl
            AppLanguage.ENGLISH -> LayoutDirection.Ltr
            AppLanguage.SYSTEM -> {
                val sysLocale = context.resources.configuration.locales[0]
                if (sysLocale.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
            }
        }
    }
}
