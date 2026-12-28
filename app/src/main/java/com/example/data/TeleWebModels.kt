package com.example.data

enum class TelegramEngine(
  val key: String,
  val url: String,
  val label: String,
) {
  WEB_K(
    key = "web_k",
    url = "https://web.telegram.org/k/",
    label = "Web K",
  ),
  WEB_A(
    key = "web_a",
    url = "https://web.telegram.org/a/",
    label = "Web A",
  );

  fun alternate(): TelegramEngine = if (this == WEB_K) WEB_A else WEB_K

  companion object {
    fun fromKey(key: String?): TelegramEngine =
      entries.firstOrNull { it.key == key } ?: WEB_K
  }
}

enum class AppThemeMode(val key: String) {
  SYSTEM("system"),
  LIGHT("light"),
  DARK("dark");

  companion object {
    fun fromKey(key: String?): AppThemeMode =
      entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

data class SelectedMessageItem(
  val messageId: String,
  val text: String,
)

/**
 * Accumulator holding every selected ID/text item until the user taps Copy.
 * Survives Back presses, accidental selection clears, and app removal from Recents.
 */
data class CollectedIdsState(
  val items: List<String> = emptyList(),
  val reportedActiveCount: Int = 0,
) {
  val displayCount: Int get() = items.size
  val hasCollected: Boolean get() = items.isNotEmpty()

  fun toOnePerLineText(): String = items.joinToString("\n")
}

data class TeleWebPreferences(
  val engine: TelegramEngine = TelegramEngine.WEB_K,
  val desktopMode: Boolean = false,
  val immersiveFullscreen: Boolean = false,
  val keepScreenOn: Boolean = false,
  val soundEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
  /** 0 = Auto (max hardware refresh rate), otherwise target Hz such as 30, 60, 90, 120, 144 */
  val refreshRateHz: Int = 0,
  val textZoomPercent: Int = 100,
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
) {
  val useSmoothCss: Boolean get() = refreshRateHz == 0 || refreshRateHz >= 90
}

data class TeleWebUiState(
  val preferences: TeleWebPreferences = TeleWebPreferences(),
  val availableRefreshRates: List<Int> = listOf(0, 30, 60),
  val loadProgress: Int = 0,
  val isLoading: Boolean = true,
  val hasInitialLoaded: Boolean = false,
  val isOfflineError: Boolean = false,
  val errorDescription: String? = null,
  val currentUrl: String = TelegramEngine.WEB_K.url,
  val pageTitle: String = "",
  val canGoBack: Boolean = false,
  val showSettingsSheet: Boolean = false,
  val showLogoutDialog: Boolean = false,
  val collected: CollectedIdsState = CollectedIdsState(),
)

sealed interface TeleWebCommand {
  data object Reload : TeleWebCommand
  data class LoadUrl(val url: String) : TeleWebCommand
  data object ClearCache : TeleWebCommand
  data object ResetSession : TeleWebCommand
  data object ClearCollectedInWeb : TeleWebCommand
}
