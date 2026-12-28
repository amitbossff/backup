package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.TelegramEngine
import com.example.viewmodel.TeleWebViewModel
import com.example.webview.TelegramWebViewContainer
import com.example.webview.WebViewController
import kotlinx.coroutines.launch

@Composable
fun TeleWebScreen(
  viewModel: TeleWebViewModel,
  feedback: FeedbackHelper,
  useDarkTheme: Boolean,
  connectedBotLabel: String?,
  onOpenBotConsole: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val localView = LocalView.current
  val activity = LocalActivity.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val webViewController = remember { WebViewController() }
  var lastBackPressMs by remember { mutableLongStateOf(0L) }

  LaunchedEffect(uiState.preferences.soundEnabled) {
    feedback.setSoundEnabled(uiState.preferences.soundEnabled)
  }

  LaunchedEffect(uiState.preferences.hapticsEnabled) {
    feedback.setHapticsEnabled(uiState.preferences.hapticsEnabled)
  }

  LaunchedEffect(viewModel, feedback, localView) {
    viewModel.selectSoundEvents.collect {
      feedback.playSelect(localView)
    }
  }

  val showSnackbar: (String) -> Unit = remember {
    { message ->
      scope.launch {
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(message)
      }
    }
  }

  val onCopyCollected: () -> Unit = remember(viewModel, context, feedback, localView) {
    {
      val result = viewModel.copyAndClearCollected()
      if (result != null) {
        val (text, count) = result
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TeleWeb IDs", text))
        feedback.playCopy(localView)
        showSnackbar(context.getString(R.string.msg_copied_and_cleared, count))
      } else {
        feedback.playTap(localView)
        showSnackbar(context.getString(R.string.msg_nothing_to_copy))
      }
    }
  }

  // Smooth back navigation: NEVER wipes collected IDs — they stay ready at the top Copy button!
  BackHandler(enabled = true) {
    when {
      uiState.showSettingsSheet -> viewModel.setSettingsSheetVisible(false)
      webViewController.goBack() -> viewModel.onCanGoBackChanged(webViewController.canGoBack())
      else -> {
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs < 2000L) {
          viewModel.flushCollectedOnBackground()
          activity?.finish()
        } else {
          lastBackPressMs = now
          Toast.makeText(
            context,
            context.getString(R.string.msg_press_back_again),
            Toast.LENGTH_SHORT,
          ).show()
        }
      }
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
          .navigationBarsPadding()
          .imePadding()
          .padding(bottom = 8.dp),
      )
    },
  ) { _ ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Ultra-clean top bar: [Logo] TeleWeb [Web A]   [count | Copy] [Reload] [Settings]
        AnimatedVisibility(
          visible = !uiState.preferences.immersiveFullscreen,
          enter = slideInVertically { -it } + fadeIn(),
          exit = slideOutVertically { -it } + fadeOut(),
        ) {
          CompactTeleWebTopBar(
            engine = uiState.preferences.engine,
            desktopMode = uiState.preferences.desktopMode,
            collectedCount = uiState.collected.displayCount,
            onCopyCollected = onCopyCollected,
            onReload = {
              feedback.playTap(localView)
              viewModel.reload()
            },
            onOpenSettings = {
              feedback.playTap(localView)
              viewModel.setSettingsSheetVisible(true)
            },
          )
        }

        // Main WebView viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          TelegramWebViewContainer(
            initialUrl = uiState.preferences.engine.url,
            currentEngineUrl = uiState.preferences.engine.url,
            desktopMode = uiState.preferences.desktopMode,
            textZoomPercent = uiState.preferences.textZoomPercent,
            useDarkTheme = useDarkTheme,
            useSmoothCss = uiState.preferences.useSmoothCss,
            commands = viewModel.commands,
            controller = webViewController,
            onProgressChanged = viewModel::onProgressChanged,
            onPageStarted = viewModel::onPageStarted,
            onPageFinished = viewModel::onPageFinished,
            onCanGoBackChanged = viewModel::onCanGoBackChanged,
            onPageError = viewModel::onPageError,
            onItemsCaptured = viewModel::onItemsCaptured,
            onShowMessage = showSnackbar,
            modifier = Modifier
              .fillMaxSize()
              .testTag("telegram_webview"),
          )

          // Thin sleek loading progress bar along top edge
          androidx.compose.animation.AnimatedVisibility(
            visible = uiState.isLoading && uiState.hasInitialLoaded && !uiState.isOfflineError,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
          ) {
            LinearProgressIndicator(
              progress = { (uiState.loadProgress / 100f).coerceIn(0.05f, 1f) },
              color = MaterialTheme.colorScheme.primary,
              trackColor = Color.Transparent,
              modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp),
            )
          }

          // Fullscreen mode overlay:
          // - When items are collected (even after Back without copying), show ONLY [count | Copy] pill!
          // - When nothing is collected, show minimal floating Settings handle so user can exit fullscreen.
          androidx.compose.animation.AnimatedVisibility(
            visible = uiState.preferences.immersiveFullscreen && uiState.hasInitialLoaded,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(top = 8.dp, end = 10.dp),
          ) {
            if (uiState.collected.hasCollected) {
              CountCopyPill(
                count = uiState.collected.displayCount,
                onClick = onCopyCollected,
                elevated = true,
                modifier = Modifier.testTag("fullscreen_copy_pill"),
              )
            } else {
              Surface(
                onClick = { viewModel.setSettingsSheetVisible(true) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("floating_controls_button"),
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(id = R.string.cd_floating_controls),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }

          // Branded cold-start loading overlay
          androidx.compose.animation.AnimatedVisibility(
            visible = !uiState.hasInitialLoaded && !uiState.isOfflineError,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            BrandedLoadingOverlay(progress = uiState.loadProgress)
          }

          // Offline / connection error recovery screen
          androidx.compose.animation.AnimatedVisibility(
            visible = uiState.isOfflineError,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            val alternate = uiState.preferences.engine.alternate()
            OfflineErrorOverlay(
              errorDescription = uiState.errorDescription,
              alternateEngineLabel = alternate.label,
              onRetry = viewModel::retryLoad,
              onSwitchEngine = {
                viewModel.setEngine(alternate)
                showSnackbar(context.getString(R.string.msg_switched_engine, alternate.label))
              },
            )
          }
        }
      }
    }
  }

  if (uiState.showSettingsSheet) {
    SettingsBottomSheet(
      preferences = uiState.preferences,
      availableRefreshRates = uiState.availableRefreshRates,
      onDismiss = { viewModel.setSettingsSheetVisible(false) },
      onSelectEngine = { engine ->
        viewModel.setEngine(engine)
        showSnackbar(context.getString(R.string.msg_switched_engine, engine.label))
      },
      onDesktopModeChange = { enabled ->
        viewModel.setDesktopMode(enabled)
        showSnackbar(
          context.getString(
            if (enabled) R.string.msg_desktop_enabled else R.string.msg_mobile_enabled
          )
        )
      },
      onFullscreenChange = viewModel::setImmersiveFullscreen,
      onKeepScreenOnChange = viewModel::setKeepScreenOn,
      onSoundEnabledChange = { enabled ->
        viewModel.setSoundEnabled(enabled)
        feedback.setSoundEnabled(enabled)
        if (enabled) feedback.playSelect(localView)
      },
      onHapticsEnabledChange = { enabled ->
        viewModel.setHapticsEnabled(enabled)
        feedback.setHapticsEnabled(enabled)
        if (enabled) feedback.playTap(localView)
      },
      onRefreshRateChange = { hz ->
        feedback.playTap(localView)
        viewModel.setRefreshRateHz(hz)
        val label = if (hz == 0) context.getString(R.string.refresh_rate_auto) else "${hz}Hz"
        showSnackbar(context.getString(R.string.msg_refresh_rate_set, label))
      },
      onTextZoomChange = viewModel::setTextZoom,
      onThemeModeChange = viewModel::setThemeMode,
      connectedBotLabel = connectedBotLabel,
      onOpenBotConsole = {
        feedback.playTap(localView)
        onOpenBotConsole()
      },
      onOpenExternal = {
        try {
          val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uiState.currentUrl))
          context.startActivity(intent)
        } catch (_: Exception) {
          showSnackbar(context.getString(R.string.msg_no_browser))
        }
      },
      onClearCache = viewModel::clearCache,
      onRequestResetSession = { viewModel.setLogoutDialogVisible(true) },
    )
  }

  if (uiState.showLogoutDialog) {
    ConfirmResetSessionDialog(
      onConfirm = viewModel::confirmResetSession,
      onDismiss = { viewModel.setLogoutDialogVisible(false) },
    )
  }
}

@Composable
private fun CountCopyPill(
  count: Int,
  onClick: () -> Unit,
  elevated: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val hasItems = count > 0
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = if (hasItems) {
      MaterialTheme.colorScheme.primaryContainer
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    },
    border = BorderStroke(
      width = 1.dp,
      color = if (hasItems) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
      } else {
        MaterialTheme.colorScheme.outlineVariant
      },
    ),
    tonalElevation = if (elevated) 4.dp else 0.dp,
    shadowElevation = if (elevated) 4.dp else 0.dp,
    modifier = modifier.height(48.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 12.dp),
    ) {
      Text(
        text = "$count",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = if (hasItems) {
          MaterialTheme.colorScheme.onPrimaryContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
      )
      Icon(
        imageVector = Icons.Rounded.ContentCopy,
        contentDescription = stringResource(id = R.string.cd_copy_collected),
        tint = if (hasItems) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun CompactTeleWebTopBar(
  engine: TelegramEngine,
  desktopMode: Boolean,
  collectedCount: Int,
  onCopyCollected: () -> Unit,
  onReload: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .height(56.dp)
        .padding(start = 12.dp, end = 2.dp),
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(RoundedCornerShape(9.dp))
          .background(
            Brush.linearGradient(
              colors = listOf(Color(0xFF1EB1F5), Color(0xFF0061A8))
            )
          ),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_teleweb_mark),
          contentDescription = stringResource(id = R.string.cd_app_logo),
          modifier = Modifier.size(16.dp),
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Text(
        text = stringResource(id = R.string.app_name),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )

      Spacer(modifier = Modifier.width(6.dp))

      Surface(
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
      ) {
        Text(
          text = if (engine == TelegramEngine.WEB_K) {
            stringResource(id = R.string.badge_engine_k)
          } else {
            stringResource(id = R.string.badge_engine_a)
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }

      if (desktopMode) {
        Spacer(modifier = Modifier.width(4.dp))
        Surface(
          shape = RoundedCornerShape(7.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
          Text(
            text = stringResource(id = R.string.badge_desktop),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
          )
        }
      }

      Spacer(modifier = Modifier.weight(1f))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        CountCopyPill(
          count = collectedCount,
          onClick = onCopyCollected,
          modifier = Modifier.testTag("topbar_copy_pill"),
        )

        IconButton(
          onClick = onReload,
          modifier = Modifier.testTag("topbar_reload_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = stringResource(id = R.string.action_reload),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
          )
        }

        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("topbar_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = stringResource(id = R.string.action_settings),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
          )
        }
      }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.8.dp)
  }
}
