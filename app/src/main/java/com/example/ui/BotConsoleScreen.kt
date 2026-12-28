package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.BotChatSummary
import com.example.data.BotMessageItem
import com.example.data.BotTab
import com.example.data.BotUiState
import com.example.viewmodel.BotViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BotConsoleScreen(
  viewModel: BotViewModel,
  feedback: FeedbackHelper,
  onBackToWeb: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val localView = LocalView.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var showDisconnectDialog by remember { mutableStateOf(false) }

  val showMessage: (String) -> Unit = remember {
    { msg ->
      scope.launch {
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(msg)
      }
    }
  }

  val copyToClipboard: (String, String) -> Unit = remember(context, feedback, localView) {
    { label, text ->
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
      cm.setPrimaryClip(ClipData.newPlainText(label, text))
      feedback.playCopy(localView)
      showMessage(context.getString(R.string.bot_copied_msg))
    }
  }

  // Start live Bot API update polling while this screen is visible & connected
  DisposableEffect(uiState.isConnected) {
    if (uiState.isConnected) {
      viewModel.startPolling()
    }
    onDispose {
      viewModel.stopPolling()
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    showMessage(msg)
    viewModel.consumeStatusMessage()
  }

  BackHandler(enabled = true) {
    when {
      showDisconnectDialog -> showDisconnectDialog = false
      uiState.selectedChatId != null -> {
        feedback.playTap(localView)
        viewModel.closeChat()
      }
      else -> {
        feedback.playTap(localView)
        onBackToWeb()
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
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
    ) {
      // Top Bar
      BotTopBar(
        uiState = uiState,
        onBack = {
          feedback.playTap(localView)
          if (uiState.selectedChatId != null) viewModel.closeChat() else onBackToWeb()
        },
        onRefresh = {
          feedback.playTap(localView)
          viewModel.refreshUpdates(showSpinner = true)
        },
        onRequestDisconnect = {
          feedback.playTap(localView)
          showDisconnectDialog = true
        },
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.8.dp)

      if (!uiState.isConnected) {
        BotLoginView(
          uiState = uiState,
          onTokenChange = viewModel::onTokenInputChanged,
          onPasteToken = {
            feedback.playTap(localView)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clipText = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (clipText.isNotBlank()) {
              viewModel.onTokenInputChanged(clipText.trim())
            }
          },
          onConnect = {
            feedback.playTap(localView)
            viewModel.connectBot()
          },
          modifier = Modifier.weight(1f),
        )
      } else {
        AnimatedContent(
          targetState = uiState.selectedChatId,
          label = "bot_content",
          modifier = Modifier.weight(1f),
        ) { activeChatId ->
          if (activeChatId != null) {
            val threadMessages = remember(uiState.messages, activeChatId) {
              uiState.messages.filter { it.chatId == activeChatId }
            }
            BotChatThreadView(
              chatId = activeChatId,
              messages = threadMessages,
              replyDraft = uiState.replyDraft,
              isSending = uiState.isSending,
              errorMessage = uiState.errorMessage,
              onReplyChange = viewModel::onReplyDraftChanged,
              onSendReply = {
                feedback.playTap(localView)
                viewModel.sendReply()
              },
              onCopyText = { text -> copyToClipboard("Bot Message", text) },
              onCopyChatId = { copyToClipboard("Chat ID", activeChatId) },
            )
          } else {
            Column(modifier = Modifier.fillMaxSize()) {
              TabRow(
                selectedTabIndex = if (uiState.activeTab == BotTab.INBOX) 0 else 1,
                containerColor = MaterialTheme.colorScheme.surface,
              ) {
                Tab(
                  selected = uiState.activeTab == BotTab.INBOX,
                  onClick = {
                    feedback.playTap(localView)
                    viewModel.setTab(BotTab.INBOX)
                  },
                  text = { Text(stringResource(id = R.string.bot_tab_inbox)) },
                  icon = {
                    Icon(
                      imageVector = Icons.Rounded.Inbox,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  },
                  modifier = Modifier.testTag("bot_tab_inbox"),
                )
                Tab(
                  selected = uiState.activeTab == BotTab.SEND,
                  onClick = {
                    feedback.playTap(localView)
                    viewModel.setTab(BotTab.SEND)
                  },
                  text = { Text(stringResource(id = R.string.bot_tab_send)) },
                  icon = {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.Send,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  },
                  modifier = Modifier.testTag("bot_tab_send"),
                )
              }

              uiState.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                ErrorBanner(message = message)
              }

              if (uiState.activeTab == BotTab.INBOX) {
                BotInboxList(
                  chats = uiState.chats,
                  isRefreshing = uiState.isRefreshing,
                  onRefresh = {
                    feedback.playTap(localView)
                    viewModel.refreshUpdates(showSpinner = true)
                  },
                  onOpenChat = { chatId ->
                    feedback.playTap(localView)
                    viewModel.openChat(chatId)
                  },
                  onCopyChatId = { chatId -> copyToClipboard("Chat ID", chatId) },
                  modifier = Modifier.weight(1f),
                )
              } else {
                BotDirectSendView(
                  targetChatId = uiState.sendTargetChatId,
                  messageText = uiState.sendMessageText,
                  useHtml = uiState.sendUseHtml,
                  isSending = uiState.isSending,
                  onTargetChange = viewModel::onSendTargetChanged,
                  onMessageChange = viewModel::onSendMessageTextChanged,
                  onUseHtmlChange = viewModel::onSendUseHtmlChanged,
                  onSend = {
                    feedback.playCopy(localView)
                    viewModel.sendDirectMessage()
                  },
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showDisconnectDialog) {
    AlertDialog(
      onDismissRequest = { showDisconnectDialog = false },
      title = { Text(stringResource(id = R.string.bot_disconnect_title)) },
      text = { Text(stringResource(id = R.string.bot_disconnect_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            showDisconnectDialog = false
            feedback.playTap(localView)
            viewModel.disconnectBot()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("bot_confirm_disconnect"),
        ) {
          Text(stringResource(id = R.string.bot_disconnect_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { showDisconnectDialog = false }) {
          Text(stringResource(id = R.string.confirm_cancel))
        }
      },
    )
  }
}

@Composable
private fun BotTopBar(
  uiState: BotUiState,
  onBack: () -> Unit,
  onRefresh: () -> Unit,
  onRequestDisconnect: () -> Unit,
) {
  val activeChat = remember(uiState.chats, uiState.selectedChatId) {
    uiState.chats.firstOrNull { it.chatId == uiState.selectedChatId }
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .height(58.dp)
      .background(MaterialTheme.colorScheme.surface)
      .padding(horizontal = 4.dp),
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier.testTag("bot_back_button"),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = stringResource(id = R.string.action_go_back),
        tint = MaterialTheme.colorScheme.onSurface,
      )
    }

    Box(
      modifier = Modifier
        .size(34.dp)
        .clip(RoundedCornerShape(11.dp))
        .background(
          Brush.linearGradient(colors = listOf(Color(0xFF1EB1F5), Color(0xFF0061A8)))
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.SmartToy,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(19.dp),
      )
    }

    Spacer(modifier = Modifier.width(10.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = when {
          activeChat != null -> activeChat.title
          uiState.profile != null -> uiState.profile.firstName
          else -> stringResource(id = R.string.bot_login_title)
        },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = when {
          activeChat != null -> if (activeChat.username.isNotBlank()) "@${activeChat.username}" else "ID: ${activeChat.chatId}"
          uiState.profile != null -> if (uiState.profile.username.isNotBlank()) "@${uiState.profile.username}" else "ID: ${uiState.profile.id}"
          else -> stringResource(id = R.string.bot_login_subtitle_short)
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (uiState.isConnected) {
      IconButton(
        onClick = onRefresh,
        modifier = Modifier.testTag("bot_refresh_button"),
      ) {
        if (uiState.isRefreshing) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = stringResource(id = R.string.action_reload),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      IconButton(
        onClick = onRequestDisconnect,
        modifier = Modifier.testTag("bot_disconnect_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Logout,
          contentDescription = stringResource(id = R.string.bot_disconnect_title),
          tint = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun BotLoginView(
  uiState: BotUiState,
  onTokenChange: (String) -> Unit,
  onPasteToken: () -> Unit,
  onConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showToken by remember { mutableStateOf(false) }

  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 28.dp)
        .widthIn(max = 460.dp),
    ) {
      Box(
        modifier = Modifier
          .size(74.dp)
          .clip(RoundedCornerShape(24.dp))
          .background(
            Brush.linearGradient(colors = listOf(Color(0xFF1EB1F5), Color(0xFF0061A8)))
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.SmartToy,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(38.dp),
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = stringResource(id = R.string.bot_login_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(6.dp))

      Text(
        text = stringResource(id = R.string.bot_login_desc),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(24.dp))

      OutlinedTextField(
        value = uiState.tokenInput,
        onValueChange = onTokenChange,
        label = { Text(stringResource(id = R.string.bot_token_label)) },
        placeholder = { Text("123456789:AAH...") },
        leadingIcon = {
          Icon(imageVector = Icons.Rounded.Key, contentDescription = null)
        },
        trailingIcon = {
          Row {
            IconButton(
              onClick = { showToken = !showToken },
              modifier = Modifier.testTag("bot_toggle_token_visibility"),
            ) {
              Icon(
                imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = stringResource(id = R.string.bot_cd_toggle_token),
              )
            }
          }
        },
        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("bot_token_input"),
      )

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedButton(
          onClick = onPasteToken,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .height(50.dp)
            .testTag("bot_paste_token_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentPaste,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(id = R.string.bot_paste_btn))
        }

        Button(
          onClick = onConnect,
          enabled = !uiState.isConnecting,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .height(50.dp)
            .testTag("bot_connect_button"),
        ) {
          if (uiState.isConnecting) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Text(
              text = stringResource(id = R.string.bot_connect_btn),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      if (!uiState.errorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(14.dp))
        ErrorBanner(message = uiState.errorMessage)
      }

      Spacer(modifier = Modifier.height(18.dp))

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(id = R.string.bot_privacy_note),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(14.dp),
        )
      }
    }
  }
}

@Composable
private fun BotInboxList(
  chats: List<BotChatSummary>,
  isRefreshing: Boolean,
  onRefresh: () -> Unit,
  onOpenChat: (String) -> Unit,
  onCopyChatId: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val timeFormat = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

  if (chats.isEmpty()) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
          modifier = Modifier.size(64.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Inbox,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(30.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = stringResource(id = R.string.bot_empty_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = stringResource(id = R.string.bot_empty_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
          onClick = onRefresh,
          enabled = !isRefreshing,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.height(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(id = R.string.bot_check_updates))
        }
      }
    }
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    items(chats, key = { it.chatId }) { chat ->
      Surface(
        onClick = { onOpenChat(chat.chatId) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("bot_chat_card_${chat.chatId}"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = chat.title.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = chat.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = timeFormat.format(Date(chat.lastTimestampSec * 1000L)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = chat.lastMessageText,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = "ID: ${chat.chatId} · ${chat.type}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = { onCopyChatId(chat.chatId) },
            modifier = Modifier.testTag("bot_copy_chat_id_${chat.chatId}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = stringResource(id = R.string.bot_cd_copy_chat_id),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BotChatThreadView(
  chatId: String,
  messages: List<BotMessageItem>,
  replyDraft: String,
  isSending: Boolean,
  errorMessage: String?,
  onReplyChange: (String) -> Unit,
  onSendReply: () -> Unit,
  onCopyText: (String) -> Unit,
  onCopyChatId: () -> Unit,
) {
  val listState = rememberLazyListState()
  val timeFormat = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Small bar with quick copy chat ID
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onCopyChatId),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Text(
          text = "Chat ID: $chatId",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
          imageVector = Icons.Rounded.ContentCopy,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(14.dp),
        )
      }
    }

    if (!errorMessage.isNullOrBlank()) {
      ErrorBanner(message = errorMessage)
    }

    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      items(messages, key = { it.key }) { msg ->
        Row(
          horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Surface(
            onClick = { onCopyText(msg.text) },
            shape = RoundedCornerShape(
              topStart = 16.dp,
              topEnd = 16.dp,
              bottomStart = if (msg.isOutgoing) 16.dp else 4.dp,
              bottomEnd = if (msg.isOutgoing) 4.dp else 16.dp,
            ),
            color = if (msg.isOutgoing) {
              MaterialTheme.colorScheme.primaryContainer
            } else {
              MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 310.dp),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
              if (!msg.isOutgoing && msg.senderName.isNotBlank()) {
                Text(
                  text = msg.senderName,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(2.dp))
              }
              Text(
                text = msg.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (msg.isOutgoing) {
                  MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = timeFormat.format(Date(msg.timestampSec * 1000L)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface)
        .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
      OutlinedTextField(
        value = replyDraft,
        onValueChange = onReplyChange,
        placeholder = { Text(stringResource(id = R.string.bot_reply_hint)) },
        shape = RoundedCornerShape(22.dp),
        maxLines = 3,
        modifier = Modifier
          .weight(1f)
          .testTag("bot_reply_input"),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Surface(
        onClick = { if (!isSending && replyDraft.isNotBlank()) onSendReply() },
        shape = CircleShape,
        color = if (replyDraft.isNotBlank()) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier
          .size(48.dp)
          .testTag("bot_send_reply_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          if (isSending) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = stringResource(id = R.string.bot_send_btn),
              tint = if (replyDraft.isNotBlank()) {
                MaterialTheme.colorScheme.onPrimary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BotDirectSendView(
  targetChatId: String,
  messageText: String,
  useHtml: Boolean,
  isSending: Boolean,
  onTargetChange: (String) -> Unit,
  onMessageChange: (String) -> Unit,
  onUseHtmlChange: (Boolean) -> Unit,
  onSend: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(18.dp),
  ) {
    OutlinedTextField(
      value = targetChatId,
      onValueChange = onTargetChange,
      label = { Text(stringResource(id = R.string.bot_target_label)) },
      placeholder = { Text("@channel or -1001234567890") },
      leadingIcon = {
        Icon(imageVector = Icons.Rounded.AlternateEmail, contentDescription = null)
      },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bot_target_input"),
    )

    Spacer(modifier = Modifier.height(14.dp))

    OutlinedTextField(
      value = messageText,
      onValueChange = onMessageChange,
      label = { Text(stringResource(id = R.string.bot_message_label)) },
      placeholder = { Text(stringResource(id = R.string.bot_message_hint)) },
      minLines = 4,
      maxLines = 8,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bot_direct_message_input"),
    )

    Spacer(modifier = Modifier.height(12.dp))

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onUseHtmlChange(!useHtml) }
          .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(id = R.string.bot_html_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.bot_html_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(checked = useHtml, onCheckedChange = onUseHtmlChange)
      }
    }

    Spacer(modifier = Modifier.height(18.dp))

    Button(
      onClick = onSend,
      enabled = !isSending && targetChatId.isNotBlank() && messageText.isNotBlank(),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .height(50.dp)
        .testTag("bot_direct_send_button"),
    ) {
      if (isSending) {
        CircularProgressIndicator(
          modifier = Modifier.size(20.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onPrimary,
        )
      } else {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Send,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(id = R.string.bot_send_btn),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun ErrorBanner(message: String) {
  Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 8.dp),
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onErrorContainer,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )
  }
}
