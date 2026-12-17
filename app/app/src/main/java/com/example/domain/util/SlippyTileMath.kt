package com.example.domain.util

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

data class TileCoord(
    val z: Int,
    val x: Int,
    val y: Int
)

object SlippyTileMath {
    const val ONE_HUNDRED_MILES_KM = 160.934

    fun latLonToTileFractional(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val latRad = Math.toRadians(clampedLat)
        val x = ((lon + 180.0) / 360.0) * n
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return x to y
    }

    fun tileFractionalToLatLon(x: Double, y: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val lon = x / n * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * y / n)))
        val lat = Math.toDegrees(latRad)
        return lat to lon
    }

    fun tilesForRadiusKm(
        lat: Double,
        lon: Double,
        radiusKm: Double,
        zoom: Int
    ): List<TileCoord> {
        val maxIndex = (1 shl zoom) - 1
        val dLat = radiusKm / 111.32
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.15)
        val dLon = radiusKm / (111.32 * cosLat)

        val (minXFrac, minYFrac) = latLonToTileFractional(lat + dLat, lon - dLon, zoom)
        val (maxXFrac, maxYFrac) = latLonToTileFractional(lat - dLat, lon + dLon, zoom)

        val startX = floor(minXFrac).toInt()
        val endX = floor(maxXFrac).toInt()
        val startY = floor(minYFrac).toInt().coerceIn(0, maxIndex)
        val endY = floor(maxYFrac).toInt().coerceIn(0, maxIndex)

        val result = mutableListOf<TileCoord>()
        val n = 1 shl zoom
        for (rawX in startX..endX) {
            val x = ((rawX % n) + n) % n
            for (y in startY..endY) {
                result += TileCoord(z = zoom, x = x, y = y)
            }
        }
        return result.distinct()
    }

    fun buildDownloadPlanFor100Miles(lat: Double, lon: Double): List<TileCoord> {
        val plan = mutableListOf<TileCoord>()
        plan += tilesForRadiusKm(lat, lon, ONE_HUNDRED_MILES_KM, 7)
        plan += tilesForRadiusKm(lat, lon, ONE_HUNDRED_MILES_KM, 9)
        plan += tilesForRadiusKm(lat, lon, 70.0, 10)
        plan += tilesForRadiusKm(lat, lon, 18.0, 12)
        plan += tilesForRadiusKm(lat, lon, 5.5, 13)
        return plan.distinct().take(180)
    }

    fun formatDms(lat: Double, lon: Double): String {
        fun toDms(value: Double, pos: String, neg: String): String {
            val dir = if (value >= 0) pos else neg
            val absVal = abs(value)
            val deg = absVal.toInt()
            val minFloat = (absVal - deg) * 60.0
            val min = minFloat.toInt()
            val sec = (minFloat - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f\"%s", deg, min, sec, dir)
        }
        return "${toDms(lat, "N", "S")}  ${toDms(lon, "E", "W")}"
    }
}
