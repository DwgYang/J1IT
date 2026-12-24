package com.j1it.app.ui.wheel

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object LocationHelper {
  fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  /**
   * Resolves the best available coordinates using GPS/network providers (works offline via GPS).
   */
  @SuppressLint("MissingPermission")
  suspend fun getCurrentOrLastLocation(context: Context): Location? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

    val lastBest = manager.getProviders(true)
      .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
      .maxByOrNull { it.time }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val preferredProvider = when {
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        else -> null
      }
      if (preferredProvider != null) {
        val fresh = withTimeoutOrNull(3500L) {
          suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
              manager.getCurrentLocation(preferredProvider, signal, context.mainExecutor) { loc ->
                if (cont.isActive) cont.resume(loc)
              }
            }.onFailure {
              if (cont.isActive) cont.resume(null)
            }
          }
        }
        if (fresh != null) return fresh
      }
    }

    return lastBest
  }

  /**
   * Attempts online geocoding of an address string; returns null when offline or unresolved.
   */
  suspend fun geocodeAddress(context: Context, address: String): Pair<Double, Double>? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())

    return withContext(Dispatchers.IO) {
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine { cont ->
              geocoder.getFromLocationName(address, 1) { results ->
                val first = results.firstOrNull()
                if (cont.isActive) {
                  cont.resume(first?.let { it.latitude to it.longitude })
                }
              }
            }
          }
        } else {
          @Suppress("DEPRECATION")
          val first = geocoder.getFromLocationName(address, 1)?.firstOrNull()
          first?.let { it.latitude to it.longitude }
        }
      }.getOrNull()
    }
  }

  /**
   * Copies a user-selected image into app private storage so it stays accessible offline.
   */
  suspend fun copyImageToInternalStorage(context: Context, sourceUri: Uri): String? =
    withContext(Dispatchers.IO) {
      runCatching {
        val dir = File(context.filesDir, "images").apply { mkdirs() }
        val target = File(dir, "place_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        target.absolutePath
      }.getOrNull()
    }
}
