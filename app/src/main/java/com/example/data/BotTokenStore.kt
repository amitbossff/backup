package com.example.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists the user's connected Telegram Bot token, verified profile, and recent
 * message history strictly inside app-private SharedPreferences.
 */
class BotTokenStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun loadToken(): String = prefs.getString(KEY_TOKEN, "").orEmpty()

  fun loadOffset(): Long = prefs.getLong(KEY_OFFSET, 0L)

  fun loadProfile(): BotProfile? {
    val raw = prefs.getString(KEY_PROFILE, null) ?: return null
    return try {
      val obj = JSONObject(raw)
      BotProfile(
        id = obj.getLong("id"),
        firstName = obj.optString("firstName"),
        username = obj.optString("username"),
        canReadAllGroupMessages = obj.optBoolean("canReadAll", false),
      )
    } catch (_: Exception) {
      null
    }
  }

  fun loadMessages(): List<BotMessageItem> {
    val raw = prefs.getString(KEY_MESSAGES, null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          add(
            BotMessageItem(
              key = obj.optString("key"),
              updateId = obj.optLong("updateId"),
              messageId = obj.optLong("messageId"),
              chatId = obj.optString("chatId"),
              chatTitle = obj.optString("chatTitle"),
              chatUsername = obj.optString("chatUsername"),
              chatType = obj.optString("chatType"),
              senderName = obj.optString("senderName"),
              text = obj.optString("text"),
              timestampSec = obj.optLong("timestampSec"),
              isOutgoing = obj.optBoolean("isOutgoing", false),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun saveSession(token: String, profile: BotProfile) {
    val obj = JSONObject()
      .put("id", profile.id)
      .put("firstName", profile.firstName)
      .put("username", profile.username)
      .put("canReadAll", profile.canReadAllGroupMessages)
    prefs.edit()
      .putString(KEY_TOKEN, token)
      .putString(KEY_PROFILE, obj.toString())
      .apply()
  }

  fun saveMessages(messages: List<BotMessageItem>, offset: Long) {
    val trimmed = messages.takeLast(MAX_STORED_MESSAGES)
    val arr = JSONArray()
    trimmed.forEach { msg ->
      arr.put(
        JSONObject()
          .put("key", msg.key)
          .put("updateId", msg.updateId)
          .put("messageId", msg.messageId)
          .put("chatId", msg.chatId)
          .put("chatTitle", msg.chatTitle)
          .put("chatUsername", msg.chatUsername)
          .put("chatType", msg.chatType)
          .put("senderName", msg.senderName)
          .put("text", msg.text)
          .put("timestampSec", msg.timestampSec)
          .put("isOutgoing", msg.isOutgoing)
      )
    }
    prefs.edit()
      .putString(KEY_MESSAGES, arr.toString())
      .putLong(KEY_OFFSET, offset)
      .apply()
  }

  fun clearSession() {
    prefs.edit().clear().commit()
  }

  companion object {
    private const val PREFS_NAME = "teleweb_bot_store"
    private const val KEY_TOKEN = "bot_token"
    private const val KEY_PROFILE = "bot_profile"
    private const val KEY_MESSAGES = "bot_messages"
    private const val KEY_OFFSET = "bot_offset"
    private const val MAX_STORED_MESSAGES = 300
  }
}
