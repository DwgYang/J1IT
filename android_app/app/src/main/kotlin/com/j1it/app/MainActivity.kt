package com.j1it.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.j1it.app.ui.theme.J1ITTheme

class MainActivity : ComponentActivity() {
  private var sharedLink by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    extractSharedUrl(intent)?.let { sharedLink = it }

    enableEdgeToEdge()
    setContent {
      J1ITTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(
            sharedLink = sharedLink,
            onSharedLinkConsumed = { sharedLink = null },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractSharedUrl(intent)?.let { sharedLink = it }
  }

  private fun extractSharedUrl(intent: Intent?): String? {
    if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
    val rawText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
    val urlRegex = Regex("""https?://\S+""")
    return urlRegex.find(rawText)?.value ?: rawText.trim().takeIf { it.isNotEmpty() }
  }
}
