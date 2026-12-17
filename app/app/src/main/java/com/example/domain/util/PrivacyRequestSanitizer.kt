package com.example.domain.util

import com.example.domain.model.LocationPoint
import java.io.IOException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * Enforces Vigil's zero-telemetry, read-only request posture:
 * - Blocks all non-read-only HTTP methods (only GET/HEAD permitted).
 * - Blocks outbound requests to Google / Firebase / analytics / ad-measurement domains.
 * - Masks exact GPS coordinates to coarse grids before sending any public weather/hazard GET request.
 * - Never sends GPS coordinates or device identifiers to news/unrest feeds.
 */
object PrivacyRequestSanitizer {

    private val ALLOWED_READ_ONLY_METHODS = setOf("GET", "HEAD")

    private val BLOCKED_HOST_SUFFIXES = listOf(
        "google.com",
        "googleapis.com",
        "gstatic.com",
        "google-analytics.com",
        "googletagmanager.com",
        "firebaseio.com",
        "firebaseapp.com",
        "crashlytics.com",
        "app-measurement.com",
        "doubleclick.net"
    )

    @Throws(IOException::class)
    fun validateReadOnlyMethod(method: String) {
        if (method.uppercase(Locale.US) !in ALLOWED_READ_ONLY_METHODS) {
            throw IOException("Blocked outbound non-read-only HTTP method: $method")
        }
    }

    @Throws(IOException::class)
    fun validateRequestHost(host: String) {
        val normalized = host.lowercase(Locale.US).trim().trimEnd('.')
        val isBlocked = BLOCKED_HOST_SUFFIXES.any { suffix ->
            normalized == suffix || normalized.endsWith(".$suffix")
        }
        if (isBlocked) {
            throw IOException("Blocked outbound request to prohibited telemetry/Google host: $host")
        }
    }

    /**
     * Rounds coordinates to a 0.02° grid (~2.2 km) for weather, air quality, and NWS zone alerts.
     * Prevents leaking street/building-level position while preserving accurate local forecasts and county alerts.
     */
    fun maskCoordinateForLocalWeather(value: Double): Double {
        return round(value / 0.02) * 0.02
    }

    /**
     * Rounds coordinates to a 0.1° grid (~11 km) for regional seismic (50–500 km) and 100-mile elevation grids.
     */
    fun maskCoordinateForRegionalHazard(value: Double): Double {
        return round(value / 0.1) * 0.1
    }

    /**
     * Returns a strictly generic global conflict/emergency query without any user location names.
     */
    fun anonymousConflictQuery(): String {
        return "(protest OR \"civil unrest\" OR conflict OR evacuation OR blackout) sourcelang:english"
    }

    /**
     * Builds a GDELT query that preserves regional relevance for manually chosen sectors
     * while keeping live GPS coordinates completely private.
     */
    fun buildConflictQuery(location: LocationPoint): String {
        if (location.isDeviceGps) return anonymousConflictQuery()
        val regionHint = location.adminArea
            .takeIf { it.isNotBlank() && !it.startsWith("On-Device", ignoreCase = true) }
            ?.split(",")
            ?.firstOrNull()
            ?.trim()
            ?: location.displayName
                .takeIf {
                    it.isNotBlank() &&
                        !it.equals("Current Position", ignoreCase = true) &&
                        !it.startsWith("GPS ", ignoreCase = true)
                }
        val cleanHint = regionHint?.replace("\"", "")?.trim()
        return if (cleanHint != null && cleanHint.length >= 3) {
            "(\"$cleanHint\" OR \"civil unrest\" OR protest OR evacuation OR conflict OR outage) sourcelang:english"
        } else {
            anonymousConflictQuery()
        }
    }

    /**
     * Generates an on-device sector label from GPS coordinates without calling any external geocoder.
     */
    fun formatLocalGpsLabel(latitude: Double, longitude: Double): String {
        val ns = if (latitude >= 0.0) "N" else "S"
        val ew = if (longitude >= 0.0) "E" else "W"
        return String.format(Locale.US, "GPS %.2f°%s, %.2f°%s", abs(latitude), ns, abs(longitude), ew)
    }
}
