package com.example.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/**
 * Persists the single live uncopied list of collected IDs/text items so selections stay
 * intact across Back presses, accidental clears, and swiping the app out of Recents.
 * Cleared immediately when the user taps Copy.
 */
class CollectedIdsStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): List<String> {
    val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val value = arr.optString(i)
          if (value.isNotBlank()) add(value)
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun save(items: List<String>, commitNow: Boolean = false) {
    val arr = JSONArray()
    items.forEach { arr.put(it) }
    val editor = prefs.edit().putString(KEY_ITEMS, arr.toString())
    if (commitNow) editor.commit() else editor.apply()
  }

  fun clear() {
    prefs.edit().remove(KEY_ITEMS).commit()
  }

  companion object {
    private const val PREFS_NAME = "teleweb_collected_ids"
    private const val KEY_ITEMS = "collected_items"

    private val COMMA_NUMBERS_REGEX = Regex("^\\s*\\d+(?:\\s*,\\s*\\d+)+\\s*$")
    private val LONG_ID_REGEX = Regex("\\b\\d{5,16}\\b")
    private val ANY_NUMBER_REGEX = Regex("\\d+")

    /**
     * Extracts clean entries from selected Telegram messages:
     * - If a caption contains numeric IDs (e.g. `9239109265` or `631,8768428455,7001168103`),
     *   extracts each ID cleanly.
     * - Otherwise keeps the cleaned caption/message text so nothing is lost.
     */
    fun extractEntries(items: List<SelectedMessageItem>): List<String> {
      val result = LinkedHashSet<String>()
      for (item in items) {
        val text = item.text.trim()
        if (text.isEmpty()) continue
        if (COMMA_NUMBERS_REGEX.matches(text)) {
          ANY_NUMBER_REGEX.findAll(text).forEach { result.add(it.value) }
        } else {
          val longMatches = LONG_ID_REGEX.findAll(text).toList()
          if (longMatches.isNotEmpty()) {
            longMatches.forEach { result.add(it.value) }
          } else {
            result.add(text)
          }
        }
      }
      return result.toList()
    }
  }
}
