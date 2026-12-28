package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.PreferencesRepository
import com.example.data.TeleWebPreferences
import com.example.data.TelegramEngine
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
  preferences: TeleWebPreferences,
  availableRefreshRates: List<Int>,
  onDismiss: () -> Unit,
  onSelectEngine: (TelegramEngine) -> Unit,
  onDesktopModeChange: (Boolean) -> Unit,
  onFullscreenChange: (Boolean) -> Unit,
  onKeepScreenOnChange: (Boolean) -> Unit,
  onSoundEnabledChange: (Boolean) -> Unit,
  onHapticsEnabledChange: (Boolean) -> Unit,
  onRefreshRateChange: (Int) -> Unit,
  onTextZoomChange: (Int) -> Unit,
  onThemeModeChange: (AppThemeMode) -> Unit,
  connectedBotLabel: String?,
  onOpenBotConsole: () -> Unit,
  onOpenExternal: () -> Unit,
  onClearCache: () -> Unit,
  onRequestResetSession: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
        .padding(bottom = 20.dp),
    ) {
      // Sheet Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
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
            modifier = Modifier.size(24.dp),
          )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(id = R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.settings_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      // Section: Telegram Web Engine
      SectionHeader(title = stringResource(id = R.string.section_client))
      Spacer(modifier = Modifier.height(10.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        EngineCard(
          title = stringResource(id = R.string.engine_k_title),
          subtitle = stringResource(id = R.string.engine_k_desc),
          selected = preferences.engine == TelegramEngine.WEB_K,
          onClick = {
            onSelectEngine(TelegramEngine.WEB_K)
            onDismiss()
          },
          modifier = Modifier
            .weight(1f)
            .testTag("engine_web_k_card"),
        )
        EngineCard(
          title = stringResource(id = R.string.engine_a_title),
          subtitle = stringResource(id = R.string.engine_a_desc),
          selected = preferences.engine == TelegramEngine.WEB_A,
          onClick = {
            onSelectEngine(TelegramEngine.WEB_A)
            onDismiss()
          },
          modifier = Modifier
            .weight(1f)
            .testTag("engine_web_a_card"),
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Section: Bot Account
      SectionHeader(title = stringResource(id = R.string.section_bot))
      Spacer(modifier = Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (!connectedBotLabel.isNullOrBlank()) {
          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
          MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
          1.dp,
          if (!connectedBotLabel.isNullOrBlank()) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
          } else {
            MaterialTheme.colorScheme.outlineVariant
          },
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        SettingsActionRow(
          icon = Icons.Rounded.SmartToy,
          iconTint = MaterialTheme.colorScheme.primary,
          title = stringResource(id = R.string.action_bot_login),
          subtitle = if (!connectedBotLabel.isNullOrBlank()) {
            stringResource(id = R.string.action_bot_connected, connectedBotLabel)
          } else {
            stringResource(id = R.string.action_bot_login_desc)
          },
          onClick = {
            onDismiss()
            onOpenBotConsole()
          },
          testTag = "action_bot_login_row",
        )
      }

      Spacer(modifier = Modifier.height(22.dp))

      // Section: Display & View (includes Mobile/PC switch + Refresh Rate chips)
      SectionHeader(title = stringResource(id = R.string.section_display))
      Spacer(modifier = Modifier.height(8.dp))

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          SettingsToggleRow(
            icon = Icons.Rounded.Computer,
            title = stringResource(id = R.string.pref_desktop_title),
            subtitle = stringResource(id = R.string.pref_desktop_desc),
            checked = preferences.desktopMode,
            onCheckedChange = onDesktopModeChange,
            testTag = "toggle_desktop_mode",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
          SettingsToggleRow(
            icon = Icons.Rounded.Fullscreen,
            title = stringResource(id = R.string.pref_fullscreen_title),
            subtitle = stringResource(id = R.string.pref_fullscreen_desc),
            checked = preferences.immersiveFullscreen,
            onCheckedChange = onFullscreenChange,
            testTag = "toggle_fullscreen",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
          SettingsToggleRow(
            icon = Icons.Rounded.VolumeUp,
            title = stringResource(id = R.string.pref_sound_title),
            subtitle = stringResource(id = R.string.pref_sound_desc),
            checked = preferences.soundEnabled,
            onCheckedChange = onSoundEnabledChange,
            testTag = "toggle_sound_enabled",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
          SettingsToggleRow(
            icon = Icons.Rounded.Vibration,
            title = stringResource(id = R.string.pref_haptics_title),
            subtitle = stringResource(id = R.string.pref_haptics_desc),
            checked = preferences.hapticsEnabled,
            onCheckedChange = onHapticsEnabledChange,
            testTag = "toggle_haptics_enabled",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
          SettingsToggleRow(
            icon = Icons.Rounded.WbSunny,
            title = stringResource(id = R.string.pref_keep_screen_on_title),
            subtitle = stringResource(id = R.string.pref_keep_screen_on_desc),
            checked = preferences.keepScreenOn,
            onCheckedChange = onKeepScreenOnChange,
            testTag = "toggle_keep_screen_on",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))

          // Refresh Rate Selector (Auto, 30Hz, 60Hz, 90Hz, 120Hz, 144Hz...)
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = stringResource(id = R.string.pref_refresh_rate_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = if (preferences.refreshRateHz == 0) {
                  stringResource(id = R.string.refresh_rate_auto)
                } else {
                  "${preferences.refreshRateHz}Hz"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              availableRefreshRates.forEach { hz ->
                val selected = preferences.refreshRateHz == hz
                val label = if (hz == 0) stringResource(id = R.string.refresh_rate_auto) else "${hz}Hz"
                FilterChip(
                  selected = selected,
                  onClick = { onRefreshRateChange(hz) },
                  label = {
                    Text(
                      text = label,
                      style = MaterialTheme.typography.labelMedium,
                      maxLines = 1,
                    )
                  },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("refresh_rate_chip_$hz"),
                )
              }
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))

          // Text Zoom Slider
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = Icons.Rounded.TextFields,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = stringResource(id = R.string.pref_text_zoom_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "${preferences.textZoomPercent}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Slider(
              value = preferences.textZoomPercent.toFloat(),
              onValueChange = { onTextZoomChange(it.roundToInt()) },
              valueRange = PreferencesRepository.MIN_TEXT_ZOOM.toFloat()..PreferencesRepository.MAX_TEXT_ZOOM.toFloat(),
              steps = 9,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("slider_text_zoom"),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Theme Mode Chips
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = Icons.Rounded.Brightness4,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(id = R.string.pref_theme_title),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        ThemeChip(
          label = stringResource(id = R.string.theme_system),
          icon = Icons.Rounded.BrightnessAuto,
          selected = preferences.themeMode == AppThemeMode.SYSTEM,
          onClick = { onThemeModeChange(AppThemeMode.SYSTEM) },
          modifier = Modifier.weight(1f).testTag("theme_system_chip"),
        )
        ThemeChip(
          label = stringResource(id = R.string.theme_light),
          icon = Icons.Rounded.LightMode,
          selected = preferences.themeMode == AppThemeMode.LIGHT,
          onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
          modifier = Modifier.weight(1f).testTag("theme_light_chip"),
        )
        ThemeChip(
          label = stringResource(id = R.string.theme_dark),
          icon = Icons.Rounded.DarkMode,
          selected = preferences.themeMode == AppThemeMode.DARK,
          onClick = { onThemeModeChange(AppThemeMode.DARK) },
          modifier = Modifier.weight(1f).testTag("theme_dark_chip"),
        )
      }

      Spacer(modifier = Modifier.height(22.dp))

      // Section: Session & Storage
      SectionHeader(title = stringResource(id = R.string.section_storage))
      Spacer(modifier = Modifier.height(8.dp))

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          SettingsActionRow(
            icon = Icons.Rounded.OpenInBrowser,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(id = R.string.action_open_external),
            subtitle = "web.telegram.org",
            onClick = {
              onDismiss()
              onOpenExternal()
            },
            testTag = "action_open_external_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
          SettingsActionRow(
            icon = Icons.Rounded.CleaningServices,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(id = R.string.action_clear_cache),
            subtitle = stringResource(id = R.string.action_clear_cache_desc),
            onClick = {
              onClearCache()
              onDismiss()
            },
            testTag = "action_clear_cache_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
          SettingsActionRow(
            icon = Icons.Rounded.Logout,
            iconTint = MaterialTheme.colorScheme.error,
            title = stringResource(id = R.string.action_clear_session),
            subtitle = stringResource(id = R.string.action_clear_session_desc),
            titleColor = MaterialTheme.colorScheme.error,
            onClick = onRequestResetSession,
            testTag = "action_reset_session_row",
          )
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = stringResource(id = R.string.footer_version, BuildConfig.VERSION_NAME),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
fun ConfirmResetSessionDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = stringResource(id = R.string.confirm_logout_title),
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Text(
        text = stringResource(id = R.string.confirm_logout_body),
        style = MaterialTheme.typography.bodyLarge,
      )
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        colors = ButtonDefaults.textButtonColors(
          contentColor = MaterialTheme.colorScheme.error,
        ),
        modifier = Modifier.testTag("confirm_logout_button"),
      ) {
        Text(stringResource(id = R.string.confirm_logout_positive))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_logout_button"),
      ) {
        Text(stringResource(id = R.string.confirm_cancel))
      }
    },
  )
}

@Composable
private fun SectionHeader(title: String) {
  Text(
    text = title.uppercase(),
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(horizontal = 4.dp),
  )
}

@Composable
private fun EngineCard(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor = if (selected) {
    MaterialTheme.colorScheme.primaryContainer
  } else {
    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
  }
  val borderColor = if (selected) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.outlineVariant
  }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = if (selected) {
          MaterialTheme.colorScheme.onPrimaryContainer
        } else {
          MaterialTheme.colorScheme.onSurface
        },
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = if (selected) {
          MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      )
    }
  }
}

@Composable
private fun SettingsToggleRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(role = Role.Switch) { onCheckedChange(!checked) }
      .padding(horizontal = 16.dp, vertical = 12.dp)
      .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
    )
  }
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  titleColor: Color = MaterialTheme.colorScheme.onSurface,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = titleColor,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ThemeChip(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
    },
    colors = FilterChipDefaults.filterChipColors(
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    modifier = modifier.height(48.dp),
  )
}
