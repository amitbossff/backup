package com.example.data

import android.content.Context
import android.content.SharedPreferences

class PreferencesRepository(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): TeleWebPreferences {
    val engine = TelegramEngine.fromKey(prefs.getString(KEY_ENGINE, TelegramEngine.WEB_K.key))
    val desktopMode = prefs.getBoolean(KEY_DESKTOP_MODE, false)
    val fullscreen = prefs.getBoolean(KEY_FULLSCREEN, false)
    val keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
    val refreshRateHz = prefs.getInt(KEY_REFRESH_RATE_HZ, 0).coerceAtLeast(0)
    val textZoom = prefs.getInt(KEY_TEXT_ZOOM, DEFAULT_TEXT_ZOOM).coerceIn(MIN_TEXT_ZOOM, MAX_TEXT_ZOOM)
    val themeMode = AppThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.key))
    return TeleWebPreferences(
      engine = engine,
      desktopMode = desktopMode,
      immersiveFullscreen = fullscreen,
      keepScreenOn = keepScreenOn,
      refreshRateHz = refreshRateHz,
      textZoomPercent = textZoom,
      themeMode = themeMode,
    )
  }

  fun saveEngine(engine: TelegramEngine) {
    prefs.edit().putString(KEY_ENGINE, engine.key).apply()
  }

  fun saveDesktopMode(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DESKTOP_MODE, enabled).apply()
  }

  fun saveFullscreen(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_FULLSCREEN, enabled).apply()
  }

  fun saveKeepScreenOn(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
  }

  fun saveRefreshRateHz(hz: Int) {
    prefs.edit().putInt(KEY_REFRESH_RATE_HZ, hz.coerceAtLeast(0)).apply()
  }

  fun saveTextZoom(percent: Int) {
    prefs.edit().putInt(KEY_TEXT_ZOOM, percent.coerceIn(MIN_TEXT_ZOOM, MAX_TEXT_ZOOM)).apply()
  }

  fun saveThemeMode(mode: AppThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
  }

  companion object {
    private const val PREFS_NAME = "teleweb_prefs"
    private const val KEY_ENGINE = "engine"
    private const val KEY_DESKTOP_MODE = "desktop_mode"
    private const val KEY_FULLSCREEN = "immersive_fullscreen"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_REFRESH_RATE_HZ = "refresh_rate_hz"
    private const val KEY_TEXT_ZOOM = "text_zoom_percent"
    private const val KEY_THEME_MODE = "theme_mode"

    const val MIN_TEXT_ZOOM = 80
    const val MAX_TEXT_ZOOM = 130
    const val DEFAULT_TEXT_ZOOM = 100
  }
}
