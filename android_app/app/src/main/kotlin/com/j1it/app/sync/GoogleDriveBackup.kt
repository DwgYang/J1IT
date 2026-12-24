package com.j1it.app.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.j1it.app.rust.J1itEngine
import com.j1it.app.rust.Place
import com.j1it.app.rust.PlaceCategory
import com.j1it.app.rust.SyncStatus
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface DriveAuthOutcome {
  data class Ready(val accessToken: String) : DriveAuthOutcome
  data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome
}

object GoogleDriveBackup {
  private const val DRIVE_APPFOLDER_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
  private const val BACKUP_FILENAME = "j1it_places_backup.json"

  suspend fun authorizeDrive(context: Context, accountEmail: String?): Result<DriveAuthOutcome> =
    runCatching {
      val builder = AuthorizationRequest.Builder()
        .setRequestedScopes(listOf(Scope(DRIVE_APPFOLDER_SCOPE)))

      suspendCancellableCoroutine { cont ->
        Identity.getAuthorizationClient(context)
          .authorize(builder.build())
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
                cont.resume(Result.failure(IllegalStateException("Không lấy được Google Drive access token")))
            }
          }
          .addOnFailureListener { err ->
            if (cont.isActive) cont.resume(Result.failure(err))
          }
      }.getOrThrow()
    }

  fun extractAccessTokenFromResult(context: Context, data: Intent?): Result<String> = runCatching {
    val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
    authResult.accessToken ?: error("Không nhận được quyền truy cập Google Drive")
  }

  suspend fun uploadPlaces(accessToken: String, places: List<Place>): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val array = JSONArray()
        places.forEach { p ->
          array.put(
            JSONObject().apply {
              put("id", p.id)
              put("name", p.name)
              put("address", p.address)
              put("latitude", p.latitude)
              put("longitude", p.longitude)
              put("category", if (p.category == PlaceCategory.HANGOUT) "hangout" else "food")
              put("tiktok_url", p.tiktokUrl ?: JSONObject.NULL)
              put("facebook_url", p.facebookUrl ?: JSONObject.NULL)
              put("notes", p.notes ?: JSONObject.NULL)
              put("created_at", p.createdAt)
              put("updated_at", p.updatedAt)
            }
          )
        }
        val contentJson = JSONObject()
          .put("version", 1)
          .put("exported_at", System.currentTimeMillis())
          .put("places", array)
          .toString()

        val existingFileId = findBackupFileId(accessToken)
        if (existingFileId != null) {
          patchDriveFile(accessToken, existingFileId, contentJson)
        } else {
          createDriveFile(accessToken, contentJson)
        }
        places.size
      }
    }

  suspend fun restorePlaces(accessToken: String, engine: J1itEngine): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val fileId = findBackupFileId(accessToken)
          ?: error("Chưa có bản sao lưu nào trên Google Drive của bạn")
        val content = downloadDriveFile(accessToken, fileId)
        val root = JSONObject(content)
        val array = root.optJSONArray("places") ?: JSONArray()
        val places = List(array.length()) { idx ->
          val obj = array.getJSONObject(idx)
          Place(
            id = obj.getString("id"),
            name = obj.getString("name"),
            address = obj.getString("address"),
            latitude = obj.optDouble("latitude", 0.0),
            longitude = obj.optDouble("longitude", 0.0),
            category = if (obj.optString("category") == "hangout") {
              PlaceCategory.HANGOUT
            } else {
              PlaceCategory.FOOD
            },
            imagePath = null,
            tiktokUrl = obj.optString("tiktok_url").takeIf { it.isNotBlank() && it != "null" },
            facebookUrl = obj.optString("facebook_url").takeIf { it.isNotBlank() && it != "null" },
            notes = obj.optString("notes").takeIf { it.isNotBlank() && it != "null" },
            syncStatus = SyncStatus.SYNCED,
            createdAt = obj.optLong("created_at", System.currentTimeMillis()),
            updatedAt = obj.optLong("updated_at", System.currentTimeMillis()),
          )
        }
        if (places.isNotEmpty()) {
          engine.upsertSyncedPlaces(places).toInt()
        } else {
          0
        }
      }
    }

  private fun findBackupFileId(accessToken: String): String? {
    val url = URL(
      "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=name%3D%27$BACKUP_FILENAME%27&fields=files(id,name)"
    )
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 8000
      readTimeout = 12000
      setRequestProperty("Authorization", "Bearer $accessToken")
    }
    try {
      val code = conn.responseCode
      val text = readResponseText(conn, code)
      if (code !in 200..299) {
        error(formatDriveError(code, text))
      }
      val files = JSONObject(text).optJSONArray("files") ?: return null
      return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
    } finally {
      conn.disconnect()
    }
  }

  private fun createDriveFile(accessToken: String, jsonBody: String) {
    val boundary = "j1it_drive_boundary_${System.currentTimeMillis()}"
    val metadata = JSONObject()
      .put("name", BACKUP_FILENAME)
      .put("parents", JSONArray().put("appDataFolder"))
      .toString()

    val multipart = buildString {
      append("--$boundary\r\n")
      append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
      append(metadata)
      append("\r\n--$boundary\r\n")
      append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
      append(jsonBody)
      append("\r\n--$boundary--")
    }

    val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 8000
      readTimeout = 15000
      doOutput = true
      setRequestProperty("Authorization", "Bearer $accessToken")
      setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
    }
    try {
      conn.outputStream.use { it.write(multipart.toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      val text = readResponseText(conn, code)
      if (code !in 200..299) error(formatDriveError(code, text))
    } finally {
      conn.disconnect()
    }
  }

  private fun patchDriveFile(accessToken: String, fileId: String, jsonBody: String) {
    val url = URL("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media")
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "PATCH"
      connectTimeout = 8000
      readTimeout = 15000
      doOutput = true
      setRequestProperty("Authorization", "Bearer $accessToken")
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
    }
    try {
      conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      val text = readResponseText(conn, code)
      if (code !in 200..299) error(formatDriveError(code, text))
    } finally {
      conn.disconnect()
    }
  }

  private fun downloadDriveFile(accessToken: String, fileId: String): String {
    val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 8000
      readTimeout = 15000
      setRequestProperty("Authorization", "Bearer $accessToken")
    }
    try {
      val code = conn.responseCode
      val text = readResponseText(conn, code)
      if (code !in 200..299) error(formatDriveError(code, text))
      return text
    } finally {
      conn.disconnect()
    }
  }

  private fun readResponseText(conn: HttpURLConnection, code: Int): String {
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
  }

  private fun formatDriveError(code: Int, body: String): String {
    return if (code == 403 && body.contains("Drive API", ignoreCase = true)) {
      "Chưa bật Google Drive API trong Google Cloud Console (lỗi 403)."
    } else {
      "Google Drive lỗi ($code): $body"
    }
  }
}
