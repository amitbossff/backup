package com.example

import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppThemeMode
import com.example.data.BotTokenStore
import com.example.data.CollectedIdsStore
import com.example.data.PreferencesRepository
import com.example.ui.BotConsoleScreen
import com.example.ui.FeedbackHelper
import com.example.ui.TeleWebScreen
import com.example.ui.theme.TeleWebTheme
import com.example.viewmodel.BotViewModel
import com.example.viewmodel.TeleWebViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
  private val viewModel: TeleWebViewModel by viewModels {
    TeleWebViewModel.Factory(
      preferencesRepository = PreferencesRepository(applicationContext),
      collectedIdsStore = CollectedIdsStore(applicationContext),
    )
  }

  private val botViewModel: BotViewModel by viewModels {
    BotViewModel.Factory(BotTokenStore(applicationContext))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val availableRates = queryAvailableRefreshRates()
    viewModel.setAvailableRefreshRates(availableRates)
    applyRefreshRate(viewModel.uiState.value.preferences.refreshRateHz)

    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val botState by botViewModel.uiState.collectAsStateWithLifecycle()
      val feedback = remember { FeedbackHelper(applicationContext) }
      var showBotConsole by rememberSaveable { mutableStateOf(false) }

      val systemDark = isSystemInDarkTheme()
      val useDarkTheme = when (uiState.preferences.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
      }

      LaunchedEffect(uiState.preferences.keepScreenOn) {
        if (uiState.preferences.keepScreenOn) {
          window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
      }

      LaunchedEffect(uiState.preferences.refreshRateHz) {
        applyRefreshRate(uiState.preferences.refreshRateHz)
      }

      LaunchedEffect(uiState.preferences.soundEnabled) {
        feedback.setSoundEnabled(uiState.preferences.soundEnabled)
      }

      LaunchedEffect(uiState.preferences.hapticsEnabled) {
        feedback.setHapticsEnabled(uiState.preferences.hapticsEnabled)
      }

      val connectedBotLabel = botState.profile?.let {
        if (it.username.isNotBlank()) "@${it.username}" else it.firstName
      }

      TeleWebTheme(darkTheme = useDarkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
          // Keep Telegram Web mounted underneath so switching to/from Bot Console is instant
          TeleWebScreen(
            viewModel = viewModel,
            feedback = feedback,
            useDarkTheme = useDarkTheme,
            connectedBotLabel = connectedBotLabel,
            onOpenBotConsole = { showBotConsole = true },
          )

          AnimatedVisibility(
            visible = showBotConsole,
            enter = slideInHorizontally { it / 2 } + fadeIn(),
            exit = slideOutHorizontally { it / 2 } + fadeOut(),
          ) {
            BotConsoleScreen(
              viewModel = botViewModel,
              feedback = feedback,
              onBackToWeb = { showBotConsole = false },
            )
          }
        }
      }
    }
  }

  /**
   * Returns 0 ("Auto / Max") followed by 30Hz, 60Hz, and every higher refresh rate
   * supported by the phone's display (e.g. 90Hz, 120Hz, 144Hz).
   */
  private fun queryAvailableRefreshRates(): List<Int> {
    val rates = linkedSetOf(0, 30, 60)
    val displayManager = getSystemService(DisplayManager::class.java) ?: return rates.toList()
    val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return rates.toList()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      val activeMode = display.mode
      display.supportedModes
        .filter {
          it.physicalWidth == activeMode.physicalWidth &&
            it.physicalHeight == activeMode.physicalHeight
        }
        .map { it.refreshRate.roundToInt() }
        .filter { it >= 24 }
        .forEach { rates.add(it) }
    } else {
      val r = display.refreshRate.roundToInt()
      if (r >= 24) rates.add(r)
    }
    return rates.toList().sorted()
  }

  private fun applyRefreshRate(targetHz: Int) {
    val displayManager = getSystemService(DisplayManager::class.java) ?: return
    val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
    val params = window.attributes

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      val activeMode = display.mode
      val matchingResModes = display.supportedModes.filter {
        it.physicalWidth == activeMode.physicalWidth &&
          it.physicalHeight == activeMode.physicalHeight
      }
      val chosen = if (targetHz == 0) {
        matchingResModes.maxByOrNull { it.refreshRate }
          ?: display.supportedModes.maxByOrNull { it.refreshRate }
      } else {
        matchingResModes.minByOrNull { abs(it.refreshRate - targetHz.toFloat()) }
      }

      if (chosen != null) {
        params.preferredDisplayModeId = chosen.modeId
        params.preferredRefreshRate = if (targetHz == 0) chosen.refreshRate else targetHz.toFloat()
        window.attributes = params
      }
    } else {
      params.preferredRefreshRate = if (targetHz == 0) display.refreshRate else targetHz.toFloat()
      window.attributes = params
    }
  }

  override fun onStop() {
    super.onStop()
    viewModel.flushCollectedOnBackground()
  }
}
