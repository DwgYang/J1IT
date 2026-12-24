package com.j1it.app.sync

import android.content.Context
import com.j1it.app.data.GoogleSheetClient

data class SignedInUser(
  val displayName: String,
  val email: String?,
  val idToken: String?,
  val devUserId: String?,
)

object AuthPrefs {
  private const val PREF_NAME = "j1it_auth"
  private const val KEY_NAME = "display_name"
  private const val KEY_EMAIL = "email"
  private const val KEY_ID_TOKEN = "id_token"
  private const val KEY_DEV_USER = "dev_user"
  private const val KEY_BACKEND_URL = "backend_url"
  private const val KEY_SHEET_URL = "sheet_url"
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

  fun getBackendUrl(context: Context): String {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    return prefs.getString(KEY_BACKEND_URL, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_BACKEND_URL
  }

  fun saveBackendUrl(context: Context, url: String) {
    val cleaned = url.trim().trimEnd('/')
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_BACKEND_URL, cleaned.ifEmpty { DEFAULT_BACKEND_URL })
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

  fun clear(context: Context) {
    val backend = getBackendUrl(context)
    val sheet = getSheetUrl(context)
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .putString(KEY_BACKEND_URL, backend)
      .putString(KEY_SHEET_URL, sheet)
      .apply()
  }
}
