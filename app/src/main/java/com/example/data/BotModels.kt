package com.example.data

data class BotProfile(
  val id: Long,
  val firstName: String,
  val username: String,
  val canReadAllGroupMessages: Boolean = false,
)

data class BotChatSummary(
  val chatId: String,
  val title: String,
  val username: String,
  val type: String,
  val lastMessageText: String,
  val lastTimestampSec: Long,
  val messageCount: Int,
)

data class BotMessageItem(
  val key: String,
  val updateId: Long,
  val messageId: Long,
  val chatId: String,
  val chatTitle: String,
  val chatUsername: String,
  val chatType: String,
  val senderName: String,
  val text: String,
  val timestampSec: Long,
  val isOutgoing: Boolean,
)

sealed interface BotResult<out T> {
  data class Success<T>(val data: T) : BotResult<T>
  data class Error(val message: String) : BotResult<Nothing>
}

enum class BotTab {
  INBOX,
  SEND,
}

data class BotUiState(
  val isConnected: Boolean = false,
  val tokenInput: String = "",
  val profile: BotProfile? = null,
  val isConnecting: Boolean = false,
  val isRefreshing: Boolean = false,
  val isSending: Boolean = false,
  val errorMessage: String? = null,
  val activeTab: BotTab = BotTab.INBOX,
  val messages: List<BotMessageItem> = emptyList(),
  val chats: List<BotChatSummary> = emptyList(),
  val selectedChatId: String? = null,
  val replyDraft: String = "",
  val sendTargetChatId: String = "",
  val sendMessageText: String = "",
  val sendUseHtml: Boolean = false,
  val statusMessage: String? = null,
)
