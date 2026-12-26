package com.j1it.app.sync

import android.content.Context
import com.j1it.app.data.GoogleSheetClient
import org.json.JSONArray
import org.json.JSONObject

data class SignedInUser(
  val displayName: String,
  val email: String?,
  val idToken: String?,
  val devUserId: String?,
)

data class SheetProfile(
  val id: String,
  val name: String,
  val url: String,
)

object AuthPrefs {
  private const val PREF_NAME = "j1it_auth"
  private const val KEY_NAME = "display_name"
  private const val KEY_EMAIL = "email"
  private const val KEY_ID_TOKEN = "id_token"
  private const val KEY_DEV_USER = "dev_user"
  private const val KEY_BACKEND_URL = "backend_url"
  private const val KEY_SHEET_URL = "sheet_url"
  private const val KEY_SHEET_PROFILES = "sheet_profiles"
  private const val KEY_DARK_MODE = "dark_mode"
  private const val KEY_QUEST_XP = "quest_xp"
  private const val KEY_QUESTS_DONE = "quests_done"
  private const val KEY_COMBO_COUNT = "combo_count"
  private const val KEY_REMINDER_ENABLED = "reminder_enabled"
  private const val KEY_STREAK_DAYS = "streak_days"
  private const val KEY_LAST_ACTIVE_DAY = "last_active_day"
  private const val KEY_PET_SNACKS = "pet_snacks"
  private const val KEY_PET_FED = "pet_fed"
  private const val KEY_PET_TYPE = "pet_type"
  const val DEFAULT_BACKEND_URL = "http://10.0.2.2:8080"

  fun getUser(context: Context): SignedInUser? {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    val name = prefs.getString(KEY_NAME, null) ?: return null
    return SignedInUser(
      displayName = name,
      email = prefs.getString(KEY_EMAIL, null),
      idToken = prefs.getString(KEY_ID_TOKEN, null),
      devUserId = prefs.getString(KEY_DEV_USER, null),
    )
  }

  fun saveUser(context: Context, user: SignedInUser) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_NAME, user.displayName)
      .putString(KEY_EMAIL, user.email)
      .putString(KEY_ID_TOKEN, user.idToken)
      .putString(KEY_DEV_USER, user.devUserId)
      .apply()
  }

  fun getSheetUrl(context: Context): String {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    return prefs.getString(KEY_SHEET_URL, null)?.takeIf { it.isNotBlank() }
      ?: GoogleSheetClient.DEFAULT_SHEET_URL
  }

  fun saveSheetUrl(context: Context, url: String) {
    val cleaned = url.trim()
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SHEET_URL, cleaned.ifEmpty { GoogleSheetClient.DEFAULT_SHEET_URL })
      .apply()
  }

  fun getSheetProfiles(context: Context): List<SheetProfile> {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_SHEET_PROFILES, null)
    val parsed = runCatching {
      if (raw.isNullOrBlank()) return@runCatching emptyList<SheetProfile>()
      val arr = JSONArray(raw)
      List(arr.length()) { idx ->
        val o = arr.getJSONObject(idx)
        SheetProfile(
          id = o.getString("id"),
          name = o.getString("name"),
          url = o.getString("url"),
        )
      }
    }.getOrDefault(emptyList())

    return parsed.ifEmpty {
      listOf(
        SheetProfile(
          id = "default_sheet",
          name = "Mặc định",
          url = getSheetUrl(context),
        )
      )
    }
  }

  fun saveSheetProfiles(context: Context, profiles: List<SheetProfile>) {
    val arr = JSONArray()
    profiles.forEach { p ->
      arr.put(
        JSONObject()
          .put("id", p.id)
          .put("name", p.name)
          .put("url", p.url)
      )
    }
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SHEET_PROFILES, arr.toString())
      .apply()
  }

  fun isDarkMode(context: Context): Boolean =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_DARK_MODE, false)

  fun setDarkMode(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_DARK_MODE, enabled)
      .apply()
  }

  fun getQuestXp(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_QUEST_XP, 0)

  fun addQuestXp(context: Context, deltaXp: Int): Int {
    val next = getQuestXp(context) + deltaXp
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    prefs.edit()
      .putInt(KEY_QUEST_XP, next)
      .putInt(KEY_QUESTS_DONE, prefs.getInt(KEY_QUESTS_DONE, 0) + 1)
      .apply()
    return next
  }

  fun getQuestsDone(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_QUESTS_DONE, 0)

  fun getComboCount(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_COMBO_COUNT, 0)

  fun incrementComboCount(context: Context): Int {
    val next = getComboCount(context) + 1
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_COMBO_COUNT, next)
      .apply()
    return next
  }

  fun isReminderEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_REMINDER_ENABLED, false)

  fun setReminderEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_REMINDER_ENABLED, enabled)
      .apply()
  }

  fun recordDailyActivity(context: Context): Int {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    val today = java.time.LocalDate.now().toEpochDay()
    val lastDay = prefs.getLong(KEY_LAST_ACTIVE_DAY, -1L)
    val currentStreak = prefs.getInt(KEY_STREAK_DAYS, 0)
    val nextStreak = when {
      lastDay == today -> currentStreak.coerceAtLeast(1)
      lastDay == today - 1L -> currentStreak + 1
      else -> 1
    }
    prefs.edit()
      .putLong(KEY_LAST_ACTIVE_DAY, today)
      .putInt(KEY_STREAK_DAYS, nextStreak)
      .apply()
    return nextStreak
  }

  fun getStreakDays(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_STREAK_DAYS, 0)

  fun getPetSnacks(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_PET_SNACKS, 2)

  fun addPetSnacks(context: Context, delta: Int): Int {
    val next = (getPetSnacks(context) + delta).coerceAtLeast(0)
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_PET_SNACKS, next)
      .apply()
    return next
  }

  fun getPetFeedCount(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_PET_FED, 0)

  fun feedPet(context: Context): Pair<Int, Int> {
    val snacks = getPetSnacks(context)
    if (snacks <= 0) return snacks to getPetFeedCount(context)
    val nextSnacks = snacks - 1
    val nextFed = getPetFeedCount(context) + 1
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_PET_SNACKS, nextSnacks)
      .putInt(KEY_PET_FED, nextFed)
      .apply()
    return nextSnacks to nextFed
  }

  fun getPetType(context: Context): Int =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_PET_TYPE, 0)

  fun setPetType(context: Context, typeIndex: Int) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_PET_TYPE, typeIndex.coerceIn(0, 2))
      .apply()
  }

  fun clear(context: Context) {
    val sheet = getSheetUrl(context)
    val profiles = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getString(KEY_SHEET_PROFILES, null)
    val dark = isDarkMode(context)
    val xp = getQuestXp(context)
    val qDone = getQuestsDone(context)
    val combos = getComboCount(context)
    val reminder = isReminderEnabled(context)
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .putString(KEY_SHEET_URL, sheet)
      .putString(KEY_SHEET_PROFILES, profiles)
      .putBoolean(KEY_DARK_MODE, dark)
      .putInt(KEY_QUEST_XP, xp)
      .putInt(KEY_QUESTS_DONE, qDone)
      .putInt(KEY_COMBO_COUNT, combos)
      .putBoolean(KEY_REMINDER_ENABLED, reminder)
      .apply()
  }
}
