package com.j1it.app.sync

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.j1it.app.R

object GoogleAuthHelper {
  suspend fun signInWithGoogle(context: Context): Result<SignedInUser> = runCatching {
    val webClientId = context.getString(R.string.google_web_client_id).trim()
    if (webClientId.isEmpty()) {
      error(
        "Chưa cấu hình Google Web Client ID trong strings.xml.\n" +
          "Khi test trên LDPlayer/Emulator, bạn hãy bấm nút \"Dùng thử Sync Local\" bên dưới.",
      )
    }

    val credentialManager = CredentialManager.create(context)
    val googleIdOption = GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(false)
      .setServerClientId(webClientId)
      .build()

    val request = GetCredentialRequest.Builder()
      .addCredentialOption(googleIdOption)
      .build()

    val result = credentialManager.getCredential(context = context, request = request)
    val credential = result.credential
    if (credential is CustomCredential &&
      credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
      val user = SignedInUser(
        displayName = googleCred.displayName ?: googleCred.id,
        email = googleCred.id,
        idToken = googleCred.idToken,
        devUserId = null,
      )
      AuthPrefs.saveUser(context, user)
      user
    } else {
      error("Không nhận được Google ID token hợp lệ")
    }
  }

  suspend fun signOut(context: Context) {
    AuthPrefs.clear(context)
    runCatching {
      CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
  }
}
