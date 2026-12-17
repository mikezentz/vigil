package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.domain.model.LocationPoint
import com.example.domain.util.PrivacyRequestSanitizer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Pure on-device GNSS/GPS location provider using Android's native LocationManager.
 * - Does not use Google Play Services FusedLocationProvider.
 * - Never sends GPS coordinates to external reverse-geocoding servers.
 */
class DeviceLocationProvider(private val context: Context) {

    private val locationManager: LocationManager? by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentDeviceLocation(): LocationPoint? {
        if (!hasLocationPermission()) return null
        val manager = locationManager ?: return null

        val location = fetchCurrentLocation(manager) ?: fetchBestLastKnownLocation(manager) ?: return null
        return LocationPoint(
            latitude = location.latitude,
            longitude = location.longitude,
            displayName = PrivacyRequestSanitizer.formatLocalGpsLabel(location.latitude, location.longitude),
            adminArea = "On-Device GNSS",
            countryCode = "",
            isDeviceGps = true
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchCurrentLocation(manager: LocationManager): Location? {
        // Strictly use direct satellite GNSS hardware (GPS_PROVIDER) so we never trigger
        // Google Network Location Provider (Wi-Fi/cell upload) or Google Play Fused Location.
        if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return null

        return withTimeoutOrNull(6_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    LocationManagerCompat.getCurrentLocation(
                        manager,
                        LocationManager.GPS_PROVIDER,
                        signal,
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchBestLastKnownLocation(manager: LocationManager): Location? {
        // Only read already-cached on-device fixes (GPS or Passive); never initiate a network lookup.
        val candidates = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        return candidates.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }
}
