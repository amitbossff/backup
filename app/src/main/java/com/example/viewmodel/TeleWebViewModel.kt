package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppThemeMode
import com.example.data.CollectedIdsState
import com.example.data.CollectedIdsStore
import com.example.data.PreferencesRepository
import com.example.data.SelectedMessageItem
import com.example.data.TeleWebCommand
import com.example.data.TeleWebUiState
import com.example.data.TelegramEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TeleWebViewModel(
  private val preferencesRepository: PreferencesRepository,
  private val collectedIdsStore: CollectedIdsStore,
) : ViewModel() {

  private val initialPrefs = preferencesRepository.load()
  private val initialCollected = collectedIdsStore.load()

  private val _uiState = MutableStateFlow(
    TeleWebUiState(
      preferences = initialPrefs,
      currentUrl = initialPrefs.engine.url,
      collected = CollectedIdsState(items = initialCollected),
    )
  )
  val uiState: StateFlow<TeleWebUiState> = _uiState.asStateFlow()

  private val _commands = MutableSharedFlow<TeleWebCommand>(extraBufferCapacity = 8)
  val commands: SharedFlow<TeleWebCommand> = _commands.asSharedFlow()

  private val _selectSoundEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
  val selectSoundEvents: SharedFlow<Unit> = _selectSoundEvents.asSharedFlow()

  fun setAvailableRefreshRates(rates: List<Int>) {
    val clean = rates.distinct().sorted()
    _uiState.update { it.copy(availableRefreshRates = clean) }
  }

  fun onProgressChanged(progress: Int) {
    _uiState.update { state ->
      val reachedContent = progress >= 35
      state.copy(
        loadProgress = progress.coerceIn(0, 100),
        isLoading = progress in 1..99,
        hasInitialLoaded = state.hasInitialLoaded || reachedContent,
      )
    }
  }

  fun onPageStarted(url: String?) {
    _uiState.update { state ->
      state.copy(
        isLoading = true,
        isOfflineError = false,
        errorDescription = null,
        currentUrl = url ?: state.currentUrl,
      )
    }
  }

  fun onPageFinished(url: String?, title: String?, canGoBack: Boolean) {
    _uiState.update { state ->
      state.copy(
        loadProgress = 100,
        isLoading = false,
        hasInitialLoaded = true,
        currentUrl = url ?: state.currentUrl,
        pageTitle = title.orEmpty(),
        canGoBack = canGoBack,
      )
    }
  }

  fun onCanGoBackChanged(canGoBack: Boolean) {
    _uiState.update { it.copy(canGoBack = canGoBack) }
  }

  fun onPageError(description: String?) {
    _uiState.update { state ->
      state.copy(
        isLoading = false,
        hasInitialLoaded = true,
        isOfflineError = true,
        errorDescription = description,
      )
    }
  }

  /**
   * Merges newly selected message IDs/text into the persistent uncopied list.
   * Existing items are kept until the user taps Copy — even across Back presses,
   * selection clears, or background app removal.
   */
  fun onItemsCaptured(activeCount: Int, incomingItems: List<SelectedMessageItem>) {
    val incomingEntries = CollectedIdsStore.extractEntries(incomingItems)
    var shouldPlaySound = false
    _uiState.update { state ->
      val merged = LinkedHashSet<String>(state.collected.items)
      var added = false
      for (entry in incomingEntries) {
        if (merged.add(entry)) added = true
      }
      val finalList = if (added) merged.toList() else state.collected.items
      if (added) {
        collectedIdsStore.save(finalList, commitNow = true)
        shouldPlaySound = true
      }
      state.copy(
        collected = CollectedIdsState(
          items = finalList,
          reportedActiveCount = activeCount,
        )
      )
    }
    if (shouldPlaySound) {
      _selectSoundEvents.tryEmit(Unit)
    }
  }

  /**
   * Returns all collected IDs joined one-per-line (`\n`) and immediately clears
   * both the persistent store and the WebView collector so the next selection starts fresh.
   */
  fun copyAndClearCollected(): Pair<String, Int>? {
    val currentItems = _uiState.value.collected.items
    if (currentItems.isEmpty()) return null
    val text = currentItems.joinToString("\n")
    val count = currentItems.size
    collectedIdsStore.clear()
    _uiState.update {
      it.copy(collected = CollectedIdsState(items = emptyList(), reportedActiveCount = 0))
    }
    emitCommand(TeleWebCommand.ClearCollectedInWeb)
    return text to count
  }

  /**
   * Flushes current collected items synchronously on backgrounding (no clearing!).
   */
  fun flushCollectedOnBackground() {
    val currentItems = _uiState.value.collected.items
    if (currentItems.isNotEmpty()) {
      collectedIdsStore.save(currentItems, commitNow = true)
    }
  }

  fun retryLoad() {
    _uiState.update { it.copy(isOfflineError = false, errorDescription = null, isLoading = true) }
    emitCommand(TeleWebCommand.Reload)
  }

  fun reload() {
    _uiState.update { it.copy(isOfflineError = false, errorDescription = null, isLoading = true) }
    emitCommand(TeleWebCommand.Reload)
  }

  fun setEngine(engine: TelegramEngine) {
    if (_uiState.value.preferences.engine == engine && !_uiState.value.isOfflineError) return
    preferencesRepository.saveEngine(engine)
    _uiState.update { state ->
      state.copy(
        preferences = state.preferences.copy(engine = engine),
        isOfflineError = false,
        errorDescription = null,
        isLoading = true,
        loadProgress = 0,
        currentUrl = engine.url,
      )
    }
    emitCommand(TeleWebCommand.LoadUrl(engine.url))
  }

  fun setDesktopMode(enabled: Boolean) {
    if (_uiState.value.preferences.desktopMode == enabled) return
    preferencesRepository.saveDesktopMode(enabled)
    _uiState.update { state ->
      state.copy(
        preferences = state.preferences.copy(desktopMode = enabled),
        isLoading = true,
        loadProgress = 0,
      )
    }
  }

  fun setImmersiveFullscreen(enabled: Boolean) {
    preferencesRepository.saveFullscreen(enabled)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(immersiveFullscreen = enabled))
    }
  }

  fun setKeepScreenOn(enabled: Boolean) {
    preferencesRepository.saveKeepScreenOn(enabled)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(keepScreenOn = enabled))
    }
  }

  fun setSoundEnabled(enabled: Boolean) {
    preferencesRepository.saveSoundEnabled(enabled)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(soundEnabled = enabled))
    }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    preferencesRepository.saveHapticsEnabled(enabled)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(hapticsEnabled = enabled))
    }
  }

  fun setRefreshRateHz(hz: Int) {
    val clean = hz.coerceAtLeast(0)
    preferencesRepository.saveRefreshRateHz(clean)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(refreshRateHz = clean))
    }
  }

  fun setTextZoom(percent: Int) {
    val clamped = percent.coerceIn(
      PreferencesRepository.MIN_TEXT_ZOOM,
      PreferencesRepository.MAX_TEXT_ZOOM,
    )
    preferencesRepository.saveTextZoom(clamped)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(textZoomPercent = clamped))
    }
  }

  fun setThemeMode(mode: AppThemeMode) {
    preferencesRepository.saveThemeMode(mode)
    _uiState.update { state ->
      state.copy(preferences = state.preferences.copy(themeMode = mode))
    }
  }

  fun setSettingsSheetVisible(visible: Boolean) {
    _uiState.update { it.copy(showSettingsSheet = visible) }
  }

  fun setLogoutDialogVisible(visible: Boolean) {
    _uiState.update { it.copy(showLogoutDialog = visible) }
  }

  fun clearCache() {
    emitCommand(TeleWebCommand.ClearCache)
  }

  fun confirmResetSession() {
    _uiState.update {
      it.copy(
        showLogoutDialog = false,
        showSettingsSheet = false,
        isLoading = true,
        loadProgress = 0,
        isOfflineError = false,
      )
    }
    emitCommand(TeleWebCommand.ResetSession)
  }

  private fun emitCommand(command: TeleWebCommand) {
    viewModelScope.launch { _commands.emit(command) }
  }

  class Factory(
    private val preferencesRepository: PreferencesRepository,
    private val collectedIdsStore: CollectedIdsStore,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(TeleWebViewModel::class.java))
      return TeleWebViewModel(preferencesRepository, collectedIdsStore) as T
    }
  }
}
