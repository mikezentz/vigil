package com.example.domain.util

import java.util.Locale
import kotlin.math.roundToInt

object UnitFormatter {
    const val KM_TO_MILES = 0.621371
    const val KMH_TO_MPH = 0.621371
    const val METERS_TO_FEET = 3.28084
    const val METERS_PER_MILE = 1609.344
    const val HPA_TO_INHG = 0.02953
    const val MM_TO_INCHES = 0.0393701
    const val LBS_PER_KG = 2.2046226

    fun lbsToKg(lbs: Double): Double = lbs / LBS_PER_KG

    fun kgToLbs(kg: Double): Double = kg * LBS_PER_KG

    fun formatTemperature(tempC: Double, useImperial: Boolean): String {
        return if (useImperial) {
            "${((tempC * 9.0 / 5.0) + 32.0).roundToInt()}°F"
        } else {
            "${tempC.roundToInt()}°C"
        }
    }

    fun formatWindSpeed(kmh: Double, useImperial: Boolean): String {
        return if (useImperial) {
            "${(kmh * KMH_TO_MPH).roundToInt()} mph"
        } else {
            "${kmh.roundToInt()} km/h"
        }
    }

    fun formatWindPairValue(speedKmh: Double, gustsKmh: Double, useImperial: Boolean): String {
        return if (useImperial) {
            "${(speedKmh * KMH_TO_MPH).roundToInt()}/${(gustsKmh * KMH_TO_MPH).roundToInt()}"
        } else {
            "${speedKmh.roundToInt()}/${gustsKmh.roundToInt()}"
        }
    }

    fun formatWindSpeedAndGusts(speedKmh: Double, gustsKmh: Double, useImperial: Boolean): String {
        val unit = windUnitLabel(useImperial)
        return "${formatWindPairValue(speedKmh, gustsKmh, useImperial)} $unit"
    }

    fun windUnitLabel(useImperial: Boolean): String = if (useImperial) "mph" else "km/h"

    fun formatDistanceKm(km: Double, useImperial: Boolean, decimals: Int = 0): String {
        val value = if (useImperial) km * KM_TO_MILES else km
        val unit = if (useImperial) "mi" else "km"
        return if (decimals <= 0) {
            "${value.roundToInt()} $unit"
        } else {
            String.format(Locale.US, "%.${decimals}f %s", value, unit)
        }
    }

    fun formatCompactRadarRingKm(km: Double, useImperial: Boolean): String {
        return if (useImperial) {
            "${(km * KM_TO_MILES).roundToInt()}mi"
        } else {
            "${km.roundToInt()}km"
        }
    }

    fun formatVisibility(meters: Double, useImperial: Boolean): String {
        return if (useImperial) {
            val miles = meters / METERS_PER_MILE
            if (miles >= 0.2) {
                String.format(Locale.US, "%.1f mi", miles)
            } else {
                "${(meters * METERS_TO_FEET).roundToInt()} ft"
            }
        } else {
            if (meters >= 1000.0) {
                String.format(Locale.US, "%.1f km", meters / 1000.0)
            } else {
                "${meters.roundToInt()} m"
            }
        }
    }

    fun formatElevation(meters: Double, useImperial: Boolean): String {
        return if (useImperial) {
            "${(meters * METERS_TO_FEET).roundToInt()} ft"
        } else {
            "${meters.roundToInt()} m"
        }
    }

    fun formatPressure(hpa: Double, useImperial: Boolean): String {
        return if (useImperial) {
            String.format(Locale.US, "%.2f inHg", hpa * HPA_TO_INHG)
        } else {
            "${hpa.roundToInt()} hPa"
        }
    }

    fun formatPrecipitation(mm: Double, useImperial: Boolean): String {
        return if (useImperial) {
            String.format(Locale.US, "%.2f in", mm * MM_TO_INCHES)
        } else {
            String.format(Locale.US, "%.1f mm", mm)
        }
    }
}
