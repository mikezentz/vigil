package com.example.data.lightning

import com.example.domain.util.GeoMath
import kotlin.math.abs
import kotlin.math.cos

/**
 * Pure-Kotlin rolling buffer of recent Blitzortung strikes relative to the user's
 * position. Keeps only strikes within 100 km and 30 minutes; prunes on insert and
 * on summary. Thread-safe.
 */
class LightningTracker {

    data class LightningSummary(
        val nearestKm: Double?,
        val nearestBearingDeg: Double?,
        val nearestStrikeEpochMs: Long?,
        val strikesWithin40Km: Int,
        /** Speed the storm is closing at (km/h, positive = approaching); null if unknown. */
        val closingKmH: Double? = null
    )

    private data class TrackedStrike(
        val latitude: Double,
        val longitude: Double,
        val timeMs: Long
    )

    private val strikes = ArrayDeque<TrackedStrike>()

    @Volatile
    private var userLat = Double.NaN

    @Volatile
    private var userLon = Double.NaN

    // Cheap degree bounding box (~100 km) rejecting distant strikes before haversine.
    @Volatile
    private var maxLatDelta = Double.NaN

    @Volatile
    private var maxLonDelta = Double.NaN

    @Synchronized
    fun updateLocation(latitude: Double, longitude: Double) {
        if (!userLat.isNaN()) {
            val movedKm = GeoMath.haversineDistanceKm(userLat, userLon, latitude, longitude)
            if (movedKm > 5.0) {
                strikes.clear()
            }
        }
        userLat = latitude
        userLon = longitude
        maxLatDelta = 100.0 / 111.195
        val cosLat = cos(Math.toRadians(latitude)).coerceIn(0.01, 1.0)
        maxLonDelta = 100.0 / (111.195 * cosLat)
    }

    @Synchronized
    fun onStrike(latitude: Double, longitude: Double, timeMs: Long): Boolean {
        val uLat = userLat
        val uLon = userLon
        if (uLat.isNaN() || uLon.isNaN()) return false
        if (abs(latitude - uLat) > maxLatDelta || abs(longitude - uLon) > maxLonDelta) return false
        if (GeoMath.haversineDistanceKm(uLat, uLon, latitude, longitude) > 100.0) return false
        pruneLocked(timeMs)
        strikes.addLast(TrackedStrike(latitude, longitude, timeMs))
        while (strikes.size > 500) {
            strikes.removeFirst()
        }
        return true
    }

    @Synchronized
    fun summary(nowMs: Long): LightningSummary {
        pruneLocked(nowMs)
        val uLat = userLat
        val uLon = userLon
        if (uLat.isNaN() || uLon.isNaN() || strikes.isEmpty()) {
            return LightningSummary(null, null, null, 0)
        }
        var nearestDist = Double.MAX_VALUE
        var nearestBearing = 0.0
        var nearestTime: Long? = null
        var within40 = 0
        // Closing speed: nearest strike of the last 10 min against the nearest strike
        // from 10-30 min ago.
        val recentCutoff = nowMs - 10 * 60_000L
        var recentDist = Double.MAX_VALUE
        var recentTime = 0L
        var olderDist = Double.MAX_VALUE
        var olderTime = 0L
        for (s in strikes) {
            val d = GeoMath.haversineDistanceKm(uLat, uLon, s.latitude, s.longitude)
            if (d < nearestDist) {
                nearestDist = d
                nearestBearing = GeoMath.bearingDegrees(uLat, uLon, s.latitude, s.longitude)
                nearestTime = s.timeMs
            }
            if (d <= 40.0) within40++
            if (s.timeMs >= recentCutoff) {
                if (d < recentDist) {
                    recentDist = d
                    recentTime = s.timeMs
                }
            } else if (d < olderDist) {
                olderDist = d
                olderTime = s.timeMs
            }
        }
        val gapHours = (recentTime - olderTime) / 3_600_000.0
        val closing = if (recentTime > 0L && olderTime > 0L && gapHours >= 0.05) {
            (olderDist - recentDist) / gapHours
        } else {
            null
        }
        return LightningSummary(
            nearestKm = if (nearestTime != null) nearestDist else null,
            nearestBearingDeg = if (nearestTime != null) nearestBearing else null,
            nearestStrikeEpochMs = nearestTime,
            strikesWithin40Km = within40,
            closingKmH = closing
        )
    }

    private fun pruneLocked(nowMs: Long) {
        val cutoff = nowMs - 30 * 60_000L
        val uLat = userLat
        val uLon = userLon
        strikes.removeAll { s ->
            s.timeMs < cutoff ||
                (!uLat.isNaN() &&
                    GeoMath.haversineDistanceKm(uLat, uLon, s.latitude, s.longitude) > 100.0)
        }
    }
}
