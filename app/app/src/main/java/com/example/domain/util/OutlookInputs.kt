package com.example.domain.util

import com.example.data.remote.dto.OpenMeteoForecastResponse
import com.example.domain.model.LocalConditions
import com.example.domain.model.OutlookHistory
import kotlin.math.roundToInt

/**
 * Packs the phone-side inputs for the watch's 6-hour weather outlook. The outlook itself
 * runs on the watch (it owns the barometer); the phone only supplies what the watch
 * cannot measure: air temperature, dew point, wind, cloud, precipitation and history.
 */
object OutlookInputs {

    const val DEFAULT_WET_SHARE = 0.09
    private const val WET_PERIOD_MM = 0.25

    /**
     * Builds the history block from an Open-Meteo response requested with
     * past_hours=24 & forecast_hours=1: 25 hourly values, index 0 = 24 h ago.
     */
    fun historyFrom(response: OpenMeteoForecastResponse?, wetShare: Double?): OutlookHistory? {
        val hourly = response?.hourly ?: return null
        val temps = hourly.temperature2m.orEmpty()
        val clouds = hourly.cloudCover.orEmpty()
        if (temps.size < 7) return null
        val firstSeven = temps.take(7).map { it ?: return null }
        val cloud24 = clouds.firstOrNull() ?: return null
        return OutlookHistory(
            tempsC24hTo18hAgo = firstSeven,
            cloudFraction24hAgo = (cloud24 / 100.0).coerceIn(0.0, 1.0),
            wetShare = wetShare
        )
    }

    /**
     * Share of consecutive 6-hour periods with measurable precipitation, from an hourly
     * precipitation series. Null when the series is too short to mean anything.
     */
    fun wetShare(hourlyPrecipMm: List<Double?>): Double? {
        val periods = hourlyPrecipMm.chunked(6).filter { it.size == 6 }
        if (periods.size < 40) return null
        val wet = periods.count { p -> p.sumOf { it ?: 0.0 } >= WET_PERIOD_MM }
        return (wet.toDouble() / periods.size).coerceIn(0.01, 0.9)
    }

    /**
     * Flat numeric array for the watch payload ("fx"):
     * [T, Td, V m/s, wind dir deg (-1 calm/unknown), cloud 0..1, precip mm/h, cloud 24 h ago,
     *  T-24h .. T-18h (7 values), wet share, isDay 0/1, southern hemisphere 0/1, gust m/s]
     */
    fun payloadArray(conditions: LocalConditions?, latitude: Double): List<Double>? {
        val c = conditions ?: return null
        val h = c.outlookHistory ?: return null
        val windMs = c.windSpeedKmh / 3.6
        val out = mutableListOf(
            r1(c.temperatureC),
            r1(c.dewPointC ?: c.temperatureC),
            r1(windMs),
            if (windMs < 0.5) -1.0 else c.windDirectionDeg.toDouble(),
            r2(c.cloudCoverPercent / 100.0),
            r1(c.precipitationRateMmH ?: 0.0),
            r2(h.cloudFraction24hAgo)
        )
        h.tempsC24hTo18hAgo.take(7).forEach { out += r1(it) }
        out += r2(h.wetShare ?: DEFAULT_WET_SHARE)
        out += if (c.isDay) 1.0 else 0.0
        out += if (latitude < 0.0) 1.0 else 0.0
        out += r1(c.windGustsKmh / 3.6)
        return out
    }

    /**
     * WMO weather codes for the watch payload ("wc"): now, then the next six forecast
     * hours. They tell the watch about precipitation types it cannot infer from surface
     * values (freezing rain, hail, drizzle).
     */
    fun weatherCodes(conditions: LocalConditions?): List<Int>? {
        val c = conditions ?: return null
        return listOf(c.weatherCode) + c.hourlyForecast.drop(1).take(6).map { it.weatherCode }
    }

    /**
     * Hourly cloud cover forecast in percent for the watch payload ("cc"): this hour, then
     * the next six. The watch averages neighbouring hours to judge the sky now and later.
     */
    fun cloudSeries(conditions: LocalConditions?): List<Int>? {
        val c = conditions ?: return null
        return c.hourlyForecast.take(7).map { it.cloudCoverPercent ?: return null }
            .takeIf { it.isNotEmpty() }
    }

    private fun r1(v: Double) = (v * 10.0).roundToInt() / 10.0
    private fun r2(v: Double) = (v * 100.0).roundToInt() / 100.0
}
