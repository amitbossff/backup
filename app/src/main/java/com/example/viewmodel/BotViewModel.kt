package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BotChatSummary
import com.example.data.BotMessageItem
import com.example.data.BotResult
import com.example.data.BotTab
import com.example.data.BotTokenStore
import com.example.data.BotUiState
import com.example.data.TelegramBotApiClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BotViewModel(
  private val store: BotTokenStore,
  private val api: TelegramBotApiClient = TelegramBotApiClient(),
) : ViewModel() {

  private var currentToken: String = store.loadToken()
  private var lastOffset: Long = store.loadOffset()
  private var pollingJob: Job? = null

  private val _uiState = MutableStateFlow(createInitialState())
  val uiState: StateFlow<BotUiState> = _uiState.asStateFlow()

  private fun createInitialState(): BotUiState {
    val profile = store.loadProfile()
    val connected = currentToken.isNotBlank() && profile != null
    val messages = if (connected) store.loadMessages() else emptyList()
    return BotUiState(
      isConnected = connected,
      profile = profile,
      messages = messages,
      chats = buildChatSummaries(messages),
    )
  }

  fun onTokenInputChanged(value: String) {
    _uiState.update { it.copy(tokenInput = value, errorMessage = null) }
  }

  fun connectBot() {
    val token = _uiState.value.tokenInput.trim()
    if (token.isEmpty()) {
      _uiState.update { it.copy(errorMessage = "Please enter your Bot Token from @BotFather.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isConnecting = true, errorMessage = null) }
      when (val res = api.getMe(token)) {
        is BotResult.Error -> {
          _uiState.update { it.copy(isConnecting = false, errorMessage = res.message) }
        }
        is BotResult.Success -> {
          val profile = res.data
          currentToken = token
          lastOffset = 0L
          store.clearSession()
          store.saveSession(token, profile)
          _uiState.update {
            BotUiState(
              isConnected = true,
              profile = profile,
              statusMessage = "Connected to @${profile.username.ifBlank { profile.firstName }}",
            )
          }
          refreshUpdates(showSpinner = true)
        }
      }
    }
  }

  fun disconnectBot() {
    stopPolling()
    currentToken = ""
    lastOffset = 0L
    store.clearSession()
    _uiState.value = BotUiState()
  }

  fun startPolling() {
    if (pollingJob?.isActive == true || !_uiState.value.isConnected) return
    pollingJob = viewModelScope.launch {
      while (isActive) {
        if (_uiState.value.isConnected) {
          refreshUpdates(showSpinner = false)
        }
        delay(4_000L)
      }
    }
  }

  fun stopPolling() {
    pollingJob?.cancel()
    pollingJob = null
  }

  fun refreshUpdates(showSpinner: Boolean = true) {
    val token = currentToken
    if (token.isBlank()) return
    viewModelScope.launch {
      if (showSpinner) _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
      when (val res = api.getUpdates(token, lastOffset)) {
        is BotResult.Error -> {
          _uiState.update { it.copy(isRefreshing = false, errorMessage = res.message) }
        }
        is BotResult.Success -> {
          val (newItems, nextOffset) = res.data
          lastOffset = nextOffset
          val merged = mergeMessages(_uiState.value.messages, newItems)
          store.saveMessages(merged, lastOffset)
          _uiState.update { state ->
            state.copy(
              isRefreshing = false,
              errorMessage = null,
              messages = merged,
              chats = buildChatSummaries(merged),
            )
          }
        }
      }
    }
  }

  fun setTab(tab: BotTab) {
    _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
  }

  fun openChat(chatId: String) {
    _uiState.update { it.copy(selectedChatId = chatId, replyDraft = "", errorMessage = null) }
  }

  fun closeChat() {
    _uiState.update { it.copy(selectedChatId = null, replyDraft = "") }
  }

  fun onReplyDraftChanged(value: String) {
    _uiState.update { it.copy(replyDraft = value) }
  }

  fun sendReply() {
    val chatId = _uiState.value.selectedChatId ?: return
    val text = _uiState.value.replyDraft.trim()
    if (text.isEmpty() || currentToken.isBlank()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSending = true, errorMessage = null) }
      when (val res = api.sendMessage(currentToken, chatId, text, useHtml = false)) {
        is BotResult.Error -> {
          _uiState.update { it.copy(isSending = false, errorMessage = res.message) }
        }
        is BotResult.Success -> {
          val merged = mergeMessages(_uiState.value.messages, listOf(res.data))
          store.saveMessages(merged, lastOffset)
          _uiState.update { state ->
            state.copy(
              isSending = false,
              replyDraft = "",
              messages = merged,
              chats = buildChatSummaries(merged),
            )
          }
        }
      }
    }
  }

  fun onSendTargetChanged(value: String) {
    _uiState.update { it.copy(sendTargetChatId = value, errorMessage = null) }
  }

  fun onSendMessageTextChanged(value: String) {
    _uiState.update { it.copy(sendMessageText = value, errorMessage = null) }
  }

  fun onSendUseHtmlChanged(enabled: Boolean) {
    _uiState.update { it.copy(sendUseHtml = enabled) }
  }

  fun sendDirectMessage() {
    val target = _uiState.value.sendTargetChatId.trim()
    val text = _uiState.value.sendMessageText.trim()
    val useHtml = _uiState.value.sendUseHtml
    if (currentToken.isBlank()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSending = true, errorMessage = null) }
      when (val res = api.sendMessage(currentToken, target, text, useHtml)) {
        is BotResult.Error -> {
          _uiState.update { it.copy(isSending = false, errorMessage = res.message) }
        }
        is BotResult.Success -> {
          val merged = mergeMessages(_uiState.value.messages, listOf(res.data))
          store.saveMessages(merged, lastOffset)
          _uiState.update { state ->
            state.copy(
              isSending = false,
              sendMessageText = "",
              messages = merged,
              chats = buildChatSummaries(merged),
              statusMessage = "Message sent to $target",
            )
          }
        }
      }
    }
  }

  fun consumeStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun mergeMessages(
    existing: List<BotMessageItem>,
    incoming: List<BotMessageItem>,
  ): List<BotMessageItem> {
    if (incoming.isEmpty()) return existing
    val map = LinkedHashMap<String, BotMessageItem>(existing.size + incoming.size)
    existing.forEach { map[it.key] = it }
    incoming.forEach { map[it.key] = it }
    return map.values.sortedBy { it.timestampSec }
  }

  private fun buildChatSummaries(messages: List<BotMessageItem>): List<BotChatSummary> {
    return messages
      .groupBy { it.chatId }
      .map { (chatId, list) ->
        val latest = list.maxByOrNull { it.timestampSec } ?: list.last()
        BotChatSummary(
          chatId = chatId,
          title = latest.chatTitle.ifBlank { "Chat $chatId" },
          username = latest.chatUsername,
          type = latest.chatType,
          lastMessageText = latest.text,
          lastTimestampSec = latest.timestampSec,
          messageCount = list.size,
        )
      }
      .sortedByDescending { it.lastTimestampSec }
  }

  override fun onCleared() {
    stopPolling()
    super.onCleared()
  }

  class Factory(
    private val store: BotTokenStore,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(BotViewModel::class.java))
      return BotViewModel(store) as T
    }
  }
}
