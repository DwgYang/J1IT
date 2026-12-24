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

  fun clear(context: Context) {
    val sheet = getSheetUrl(context)
    val profiles = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .getString(KEY_SHEET_PROFILES, null)
    val dark = isDarkMode(context)
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .putString(KEY_SHEET_URL, sheet)
      .putString(KEY_SHEET_PROFILES, profiles)
      .putBoolean(KEY_DARK_MODE, dark)
      .apply()
  }
}
