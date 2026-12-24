package com.j1it.app.sync

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object GoogleSheetWriter {
  private const val SHEETS_SCOPE = "https://www.googleapis.com/auth/spreadsheets"
  private val SHEET_ID_REGEX = Regex("""/spreadsheets/d/([a-zA-Z0-9-_]+)""")

  fun extractSpreadsheetId(sheetUrl: String): String? =
    SHEET_ID_REGEX.find(sheetUrl)?.groupValues?.get(1)

  suspend fun authorizeSheets(context: Context): Result<DriveAuthOutcome> = runCatching {
    val request = AuthorizationRequest.Builder()
      .setRequestedScopes(listOf(Scope(SHEETS_SCOPE)))
      .build()

    suspendCancellableCoroutine { cont ->
      Identity.getAuthorizationClient(context)
        .authorize(request)
        .addOnSuccessListener { result ->
          if (!cont.isActive) return@addOnSuccessListener
          val pending = result.pendingIntent
          val token = result.accessToken
          when {
            result.hasResolution() && pending != null ->
              cont.resume(Result.success(DriveAuthOutcome.NeedsConsent(pending)))
            !token.isNullOrBlank() ->
              cont.resume(Result.success(DriveAuthOutcome.Ready(token)))
            else ->
              cont.resume(Result.failure(IllegalStateException("Không lấy được quyền Google Sheets")))
          }
        }
        .addOnFailureListener { err ->
          if (cont.isActive) cont.resume(Result.failure(err))
        }
    }.getOrThrow()
  }

  fun extractAccessTokenFromResult(context: Context, data: Intent?): Result<String> = runCatching {
    val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
    authResult.accessToken ?: error("Không nhận được quyền ghi Google Sheets")
  }

  suspend fun appendPlaceRow(
    accessToken: String,
    sheetUrl: String,
    name: String,
    dish: String,
    address: String,
    reviewUrl: String,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val spreadsheetId = extractSpreadsheetId(sheetUrl)
        ?: error("Link Google Sheet không hợp lệ")

      val row = JSONArray()
        .put(name.trim())
        .put(dish.trim())
        .put(address.trim())
        .put(reviewUrl.trim().ifEmpty { "Tiktok" })
        .put("0")
        .put("Vẫn chưa đi")
        .put("")

      val body = JSONObject()
        .put("majorDimension", "ROWS")
        .put("values", JSONArray().put(row))
        .toString()

      val endpoint = URL(
        "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/A1:append?valueInputOption=USER_ENTERED"
      )
      val conn = (endpoint.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 8000
        readTimeout = 15000
        doOutput = true
        setRequestProperty("Authorization", "Bearer $accessToken")
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }

      try {
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
          if (code == 403 && text.contains("Sheets API", ignoreCase = true)) {
            error("Chưa bật Google Sheets API trong Google Cloud Console (lỗi 403).")
          }
          error("Ghi Google Sheet lỗi ($code): $text")
        }
      } finally {
        conn.disconnect()
      }
    }
  }
}
