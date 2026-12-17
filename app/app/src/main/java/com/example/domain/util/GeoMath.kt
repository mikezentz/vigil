package com.example.domain.util

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_KM = 6371.0

    fun haversineDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun bearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        val theta = atan2(y, x)
        return (Math.toDegrees(theta) + 360.0) % 360.0
    }

    fun compassCardinal(degrees: Double): String {
        val normalized = ((degrees % 360.0) + 360.0) % 360.0
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = ((normalized + 22.5) / 45.0).toInt() % 8
        return dirs[index]
    }

    /**
     * Vertex-average centroid (lat, lon) and the maximum vertex distance (km) of GeoJSON
     * Polygon/MultiPolygon coordinates. Coordinates are in GeoJSON order (lon, lat) and may
     * be nested to any depth; returns null when no coordinate pairs are present.
     */
    fun polygonCentroidAndRadiusKm(coordinates: Any?): Triple<Double, Double, Double>? {
        val points = mutableListOf<Pair<Double, Double>>() // lon to lat
        fun walk(node: Any?) {
            val list = node as? List<*> ?: return
            if (list.size >= 2 && list[0] is Number && list[1] is Number) {
                points += (list[0] as Number).toDouble() to (list[1] as Number).toDouble()
                return
            }
            list.forEach { walk(it) }
        }
        walk(coordinates)
        if (points.isEmpty()) return null
        val lon = points.sumOf { it.first } / points.size
        val lat = points.sumOf { it.second } / points.size
        val radiusKm = points.maxOf { (pLon, pLat) ->
            haversineDistanceKm(lat, lon, pLat, pLon)
        }
        return Triple(lat, lon, radiusKm)
    }

    fun formatCoordinates(lat: Double, lon: Double): String {
        val latDir = if (lat >= 0) "N" else "S"
        val lonDir = if (lon >= 0) "E" else "W"
        return String.format(
            Locale.US,
            "%.3f°%s, %.3f°%s",
            kotlin.math.abs(lat),
            latDir,
            kotlin.math.abs(lon),
            lonDir
        )
    }
}
