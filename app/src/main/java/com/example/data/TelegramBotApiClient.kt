package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Lightweight Telegram Bot API client using built-in HTTPSURLConnection (zero extra APK bloat).
 * Strictly communicates with https://api.telegram.org.
 */
class TelegramBotApiClient {

  suspend fun getMe(token: String): BotResult<BotProfile> = withContext(Dispatchers.IO) {
    val cleanToken = token.trim()
    if (!looksLikeValidToken(cleanToken)) {
      return@withContext BotResult.Error("Invalid token format. Paste the full token from @BotFather.")
    }
    when (val res = requestGet(cleanToken, "getMe")) {
      is BotResult.Error -> res
      is BotResult.Success -> {
        val result = res.data.optJSONObject("result")
          ?: return@withContext BotResult.Error("Unexpected response from Telegram.")
        BotResult.Success(
          BotProfile(
            id = result.optLong("id"),
            firstName = result.optString("first_name", "Telegram Bot"),
            username = result.optString("username", ""),
            canReadAllGroupMessages = result.optBoolean("can_read_all_group_messages", false),
          )
        )
      }
    }
  }

  suspend fun getUpdates(
    token: String,
    offset: Long,
  ): BotResult<Pair<List<BotMessageItem>, Long>> = withContext(Dispatchers.IO) {
    val path = if (offset > 0L) {
      "getUpdates?offset=$offset&limit=50&timeout=0"
    } else {
      "getUpdates?limit=50&timeout=0"
    }
    when (val res = requestGet(token.trim(), path)) {
      is BotResult.Error -> res
      is BotResult.Success -> {
        val arr = res.data.optJSONArray("result")
          ?: return@withContext BotResult.Success(emptyList<BotMessageItem>() to offset)
        var maxOffset = offset
        val items = mutableListOf<BotMessageItem>()
        for (i in 0 until arr.length()) {
          val upd = arr.optJSONObject(i) ?: continue
          val updateId = upd.optLong("update_id")
          if (updateId >= maxOffset) maxOffset = updateId + 1L

          val msg = upd.optJSONObject("message")
            ?: upd.optJSONObject("edited_message")
            ?: upd.optJSONObject("channel_post")
            ?: upd.optJSONObject("edited_channel_post")

          if (msg != null) {
            parseMessageObject(updateId, msg)?.let(items::add)
          } else {
            val cb = upd.optJSONObject("callback_query")
            val cbMsg = cb?.optJSONObject("message")
            if (cb != null && cbMsg != null) {
              val parsed = parseMessageObject(updateId, cbMsg)
              if (parsed != null) {
                items.add(
                  parsed.copy(
                    key = "cb_$updateId",
                    text = "[Button tap] ${cb.optString("data")}",
                    senderName = formatUser(cb.optJSONObject("from")).ifBlank { parsed.senderName },
                  )
                )
              }
            }
          }
        }
        BotResult.Success(items to maxOffset)
      }
    }
  }

  suspend fun sendMessage(
    token: String,
    chatId: String,
    text: String,
    useHtml: Boolean = false,
  ): BotResult<BotMessageItem> = withContext(Dispatchers.IO) {
    val cleanChat = chatId.trim()
    val cleanText = text.trim()
    if (cleanChat.isEmpty()) return@withContext BotResult.Error("Enter a valid chat ID or @username.")
    if (cleanText.isEmpty()) return@withContext BotResult.Error("Message cannot be empty.")

    val body = JSONObject()
      .put("chat_id", cleanChat)
      .put("text", cleanText)
    if (useHtml) {
      body.put("parse_mode", "HTML")
    }

    when (val res = requestPost(token.trim(), "sendMessage", body)) {
      is BotResult.Error -> res
      is BotResult.Success -> {
        val msg = res.data.optJSONObject("result")
        val parsed = if (msg != null) {
          parseMessageObject(0L, msg)?.copy(isOutgoing = true)
        } else {
          null
        }
        BotResult.Success(
          parsed ?: BotMessageItem(
            key = "out_${System.currentTimeMillis()}",
            updateId = 0L,
            messageId = 0L,
            chatId = cleanChat,
            chatTitle = cleanChat,
            chatUsername = cleanChat.removePrefix("@"),
            chatType = "private",
            senderName = "Bot",
            text = cleanText,
            timestampSec = System.currentTimeMillis() / 1000L,
            isOutgoing = true,
          )
        )
      }
    }
  }

  private fun parseMessageObject(updateId: Long, msg: JSONObject): BotMessageItem? {
    val chat = msg.optJSONObject("chat") ?: return null
    val chatId = chat.optLong("id").toString()
    val chatType = chat.optString("type", "private")
    val chatUsername = chat.optString("username", "")
    val chatTitle = when {
      chat.optString("title").isNotBlank() -> chat.optString("title")
      else -> listOf(chat.optString("first_name"), chat.optString("last_name"))
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { if (chatUsername.isNotBlank()) "@$chatUsername" else "Chat $chatId" }
    }
    val senderName = formatUser(msg.optJSONObject("from")).ifBlank { chatTitle }
    val rawText = when {
      msg.optString("text").isNotBlank() -> msg.optString("text")
      msg.optString("caption").isNotBlank() -> msg.optString("caption")
      msg.has("photo") -> "[Photo]"
      msg.has("video") -> "[Video]"
      msg.has("document") -> "[Document] ${msg.optJSONObject("document")?.optString("file_name").orEmpty()}".trim()
      msg.has("voice") -> "[Voice message]"
      msg.has("sticker") -> "[Sticker] ${msg.optJSONObject("sticker")?.optString("emoji").orEmpty()}".trim()
      msg.has("audio") -> "[Audio]"
      msg.has("location") -> "[Location]"
      else -> "[Message]"
    }
    val messageId = msg.optLong("message_id")
    val key = if (updateId > 0L) "upd_$updateId" else "msg_${chatId}_$messageId"
    return BotMessageItem(
      key = key,
      updateId = updateId,
      messageId = messageId,
      chatId = chatId,
      chatTitle = chatTitle,
      chatUsername = chatUsername,
      chatType = chatType,
      senderName = senderName,
      text = rawText,
      timestampSec = msg.optLong("date", System.currentTimeMillis() / 1000L),
      isOutgoing = false,
    )
  }

  private fun formatUser(from: JSONObject?): String {
    if (from == null) return ""
    return listOf(from.optString("first_name"), from.optString("last_name"))
      .filter { it.isNotBlank() }
      .joinToString(" ")
      .ifBlank { from.optString("username").takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty() }
  }

  private fun requestGet(token: String, methodAndQuery: String): BotResult<JSONObject> {
    var conn: HttpURLConnection? = null
    return try {
      val safeToken = URLEncoder.encode(token, "UTF-8").replace("%3A", ":")
      val url = URL("https://api.telegram.org/bot$safeToken/$methodAndQuery")
      conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 12_000
      }
      readResponse(conn)
    } catch (e: Exception) {
      BotResult.Error(e.localizedMessage ?: "Network error contacting Telegram Bot API.")
    } finally {
      conn?.disconnect()
    }
  }

  private fun requestPost(token: String, method: String, body: JSONObject): BotResult<JSONObject> {
    var conn: HttpURLConnection? = null
    return try {
      val safeToken = URLEncoder.encode(token, "UTF-8").replace("%3A", ":")
      val url = URL("https://api.telegram.org/bot$safeToken/$method")
      conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 10_000
        readTimeout = 12_000
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }
      OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
        writer.write(body.toString())
        writer.flush()
      }
      readResponse(conn)
    } catch (e: Exception) {
      BotResult.Error(e.localizedMessage ?: "Network error sending message.")
    } finally {
      conn?.disconnect()
    }
  }

  private fun readResponse(conn: HttpURLConnection): BotResult<JSONObject> {
    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
    val raw = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
    if (raw.isBlank()) {
      return BotResult.Error("Empty response (HTTP ${conn.responseCode}).")
    }
    val json = try {
      JSONObject(raw)
    } catch (_: Exception) {
      return BotResult.Error("Invalid response from Telegram (HTTP ${conn.responseCode}).")
    }
    return if (json.optBoolean("ok", false)) {
      BotResult.Success(json)
    } else {
      val desc = json.optString("description", "Telegram API error (${conn.responseCode})")
      BotResult.Error(desc)
    }
  }

  companion object {
    private val TOKEN_REGEX = Regex("^\\d{6,15}:[A-Za-z0-9_-]{25,}$")

    fun looksLikeValidToken(token: String): Boolean {
      return TOKEN_REGEX.matches(token.trim())
    }
  }
}
