package com.example.domain.util

import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.LocalConditions
import com.example.domain.model.ThreatDomain
import com.example.domain.model.ThreatDomainSummary
import com.example.domain.model.ThreatSeverity
import kotlin.math.min
import kotlin.math.roundToInt

object WmoWeatherMapper {
    fun describe(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1 -> "Mainly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog / Freezing Fog"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing Drizzle"
        61, 63 -> "Rain"
        65 -> "Heavy Rain"
        66, 67 -> "Freezing Rain"
        71, 73 -> "Snowfall"
        75 -> "Heavy Snow"
        77 -> "Snow Grains"
        80, 81 -> "Rain Showers"
        82 -> "Violent Rain Showers"
        85, 86 -> "Snow Showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm w/ Hail"
        else -> "Variable Conditions"
    }

    fun isHazardousWeatherCode(code: Int): Boolean =
        code in setOf(45, 48, 56, 57, 65, 66, 67, 75, 82, 86, 95, 96, 99)
}

object ThreatAssessor {

    private fun isGlobalBackgroundFeed(event: HazardEvent): Boolean {
        return when (event.category) {
            HazardCategory.CYBER_OUTAGE,
            HazardCategory.SPACE_WEATHER,
            HazardCategory.AGI_FRONTIER -> true
            HazardCategory.CONFLICT_UNREST -> event.distanceKm == null
            else -> false
        }
    }

    fun computeHazardThreatValue(event: HazardEvent): Int {
        val base = when (event.severity) {
            ThreatSeverity.CRITICAL -> 86
            ThreatSeverity.HIGH -> 68
            ThreatSeverity.MODERATE -> 46
            ThreatSeverity.ADVISORY -> 22
            ThreatSeverity.NORMAL -> 6
        }
        val globalBackground = isGlobalBackgroundFeed(event)
        val categoryBoost = if (globalBackground) {
            0
        } else {
            when (event.category) {
                HazardCategory.CBRN_HAZMAT -> 10
                HazardCategory.COUNTER_TRACKING -> 10
                HazardCategory.PUBLIC_SAFETY -> 8
                HazardCategory.SEISMIC, HazardCategory.WILDFIRE, HazardCategory.STORM -> 6
                HazardCategory.CONFLICT_UNREST -> 4
                else -> 0
            }
        }
        val proximityFactor = when {
            globalBackground -> 0.62
            event.distanceKm == null -> 0.85
            event.distanceKm <= 25.0 -> 1.08
            event.distanceKm <= 100.0 -> 0.96
            event.distanceKm <= 250.0 -> 0.80
            else -> 0.65
        }
        return ((base + categoryBoost) * proximityFactor).roundToInt().coerceIn(5, 100)
    }

    fun synthesizeEnvironmentalHazards(
        conditions: LocalConditions?,
        lat: Double,
        lon: Double,
        nowMs: Long
    ): List<HazardEvent> {
        if (conditions == null) return emptyList()
        val synthetic = mutableListOf<HazardEvent>()

        val aqi = conditions.usAqi
        if (aqi != null && aqi >= 101) {
            val severity = when {
                aqi >= 201 -> ThreatSeverity.CRITICAL
                aqi >= 151 -> ThreatSeverity.HIGH
                else -> ThreatSeverity.MODERATE
            }
            val label = when {
                aqi >= 201 -> "Very Unhealthy Air Quality"
                aqi >= 151 -> "Unhealthy Air Quality"
                else -> "Sensitive Groups Air Advisory"
            }
            synthetic += HazardEvent(
                id = "env_aqi_$aqi",
                title = "$label (US AQI $aqi)",
                headline = "Elevated particulate matter detected at your location",
                description = "Live Open-Meteo Air Quality readings show US AQI $aqi" +
                    (conditions.pm25?.let { " with PM2.5 at ${"%.1f".format(it)} µg/m³" } ?: "") +
                    ".",
                instruction = if (aqi >= 151) {
                    "Limit prolonged outdoor exertion and consider wearing an N95/FFP2 respirator outdoors."
                } else {
                    "Sensitive groups should reduce prolonged or heavy outdoor exertion."
                },
                category = HazardCategory.AIR_QUALITY,
                severity = severity,
                sourceName = "Open-Meteo AQI",
                sourceUrl = "https://open-meteo.com/en/docs/air-quality-api",
                latitude = lat,
                longitude = lon,
                distanceKm = 0.0,
                bearingDegrees = null,
                magnitudeOrMetric = "AQI $aqi",
                issuedAtEpochMs = nowMs,
                expiresAtEpochMs = nowMs + 3_600_000L
            )
        }

        // Carbon Monoxide / Dust plume anomaly check (CBRN / HazMat atmospheric indicator)
        val co = conditions.carbonMonoxide
        if (co != null && co >= 1000.0) {
            val severity = if (co >= 2500.0) ThreatSeverity.HIGH else ThreatSeverity.MODERATE
            synthetic += HazardEvent(
                id = "env_co_${co.toInt()}",
                title = "Elevated Carbon Monoxide Plume (${co.toInt()} µg/m³)",
                headline = "Surface CO concentration spike detected near monitored coordinates",
                description = "Atmospheric readings indicate carbon monoxide at ${co.toInt()} µg/m³, which may correlate with heavy smoke, industrial plumes, or poor dispersion.",
                instruction = "Keep indoor spaces ventilated away from smoke sources and monitor local air alerts.",
                category = HazardCategory.CBRN_HAZMAT,
                severity = severity,
                sourceName = "Open-Meteo Chem",
                sourceUrl = "https://open-meteo.com/en/docs/air-quality-api",
                latitude = lat,
                longitude = lon,
                distanceKm = 0.0,
                bearingDegrees = null,
                magnitudeOrMetric = "${co.toInt()} µg/m³",
                issuedAtEpochMs = nowMs,
                expiresAtEpochMs = nowMs + 3_600_000L
            )
        }

        if (conditions.windGustsKmh >= 55.0) {
            val severity = when {
                conditions.windGustsKmh >= 90.0 -> ThreatSeverity.HIGH
                conditions.windGustsKmh >= 70.0 -> ThreatSeverity.MODERATE
                else -> ThreatSeverity.ADVISORY
            }
            synthetic += HazardEvent(
                id = "env_wind_${conditions.windGustsKmh.toInt()}",
                title = "Strong Wind Gusts (${conditions.windGustsKmh.toInt()} km/h)",
                headline = "Sustained winds ${conditions.windSpeedKmh.toInt()} km/h from ${GeoMath.compassCardinal(conditions.windDirectionDeg.toDouble())}",
                description = "High surface wind gusts can cause flying debris, downed branches, and hazardous driving conditions.",
                instruction = "Secure loose outdoor objects and exercise caution on exposed roadways.",
                category = HazardCategory.WEATHER_ALERT,
                severity = severity,
                sourceName = "Open-Meteo Surface",
                sourceUrl = "https://open-meteo.com/",
                latitude = lat,
                longitude = lon,
                distanceKm = 0.0,
                bearingDegrees = null,
                magnitudeOrMetric = "${conditions.windGustsKmh.toInt()} km/h",
                issuedAtEpochMs = nowMs,
                expiresAtEpochMs = nowMs + 3_600_000L
            )
        }

        if (WmoWeatherMapper.isHazardousWeatherCode(conditions.weatherCode)) {
            val label = WmoWeatherMapper.describe(conditions.weatherCode)
            val severity = when (conditions.weatherCode) {
                95, 96, 99, 82, 66, 67 -> ThreatSeverity.HIGH
                65, 75, 86 -> ThreatSeverity.MODERATE
                else -> ThreatSeverity.ADVISORY
            }
            synthetic += HazardEvent(
                id = "env_wmo_${conditions.weatherCode}",
                title = "Active $label",
                headline = "Live meteorological data reports $label overhead",
                description = "Current surface observation indicates $label with visibility " +
                    (conditions.visibilityMeters?.let { "${"%.1f".format(it / 1000.0)} km" } ?: "restricted") + ".",
                instruction = if (conditions.weatherCode >= 95) {
                    "Seek sturdy indoor shelter away from windows and avoid open areas."
                } else {
                    "Allow extra travel time and monitor local radar updates."
                },
                category = HazardCategory.WEATHER_ALERT,
                severity = severity,
                sourceName = "Open-Meteo Live",
                sourceUrl = "https://open-meteo.com/",
                latitude = lat,
                longitude = lon,
                distanceKm = 0.0,
                bearingDegrees = null,
                magnitudeOrMetric = label,
                issuedAtEpochMs = nowMs,
                expiresAtEpochMs = nowMs + 3_600_000L
            )
        }

        val vis = conditions.visibilityMeters
        if (vis != null && vis < 1500.0) {
            synthetic += HazardEvent(
                id = "env_vis_${vis.toInt()}",
                title = "Low Visibility (${vis.toInt()} m)",
                headline = "Dense fog, smoke, or heavy precipitation reducing surface visibility",
                description = "Horizontal visibility has dropped below 1.5 km (${vis.toInt()} meters).",
                instruction = "Use low-beam headlights and increase following distances while driving.",
                category = HazardCategory.OTHER,
                severity = if (vis < 500.0) ThreatSeverity.MODERATE else ThreatSeverity.ADVISORY,
                sourceName = "Open-Meteo Visibility",
                sourceUrl = "https://open-meteo.com/",
                latitude = lat,
                longitude = lon,
                distanceKm = 0.0,
                bearingDegrees = null,
                magnitudeOrMetric = "${vis.toInt()} m",
                issuedAtEpochMs = nowMs,
                expiresAtEpochMs = nowMs + 3_600_000L
            )
        }

        val uv = conditions.uvIndex
        if (uv != null && uv >= 8.0 && conditions.isDay) {
            synthetic += HazardEvent(
                id = "env_uv_${uv.toInt()}",
                title = if (uv >= 11.0) "Extreme UV Exposure (UV ${"%.1f".format(uv)})" else "Very High UV Index (${"%.1f".format(uv)})",
                headline = "Elevated solar radiation levels",
                description = "Unprotected skin and eyes can burn rapidly under current solar UV index ${"%.1f".format(uv)}.",
                instruction = "Seek shade, wear UV-blocking eyewear, and apply broad-spectrum SPF 30+.",
                category = HazardCategory.OTHER,
                severity = ThreatSeverity.ADVISORY,
                sourceName = "Open-Meteo UV",
                sourceUrl = "https://open-meteo.com/",
                latitude = lat,
                longitude = lon,
                distanceKm = 0.0,
                bearingDegrees = null,
                magnitudeOrMetric = "UV ${"%.1f".format(uv)}",
                issuedAtEpochMs = nowMs,
                expiresAtEpochMs = nowMs + 3_600_000L
            )
        }

        return synthetic
    }

    fun buildDomainSummaries(
        hazards: List<HazardEvent>,
        conditions: LocalConditions?,
        agiProgress: com.example.domain.model.AgiProgressReport? = null
    ): List<ThreatDomainSummary> {
        return ThreatDomain.entries.map { domain ->
            val matching = hazards.filter { it.category in domain.categories }
            val topHazard = matching.maxByOrNull { it.threatValue }
            val maxThreat = topHazard?.threatValue ?: 0
            val elevatedCount = matching.count { it.severity.rank >= ThreatSeverity.MODERATE.rank }
            val countBonus = if (elevatedCount > 1) {
                min(10, (elevatedCount - 1) * 3)
            } else {
                min(4, (matching.size - 1).coerceAtLeast(0))
            }
            val domainValue = when {
                domain == ThreatDomain.AGI_SI && agiProgress != null -> agiProgress.horizonIndex
                matching.isNotEmpty() -> {
                    val raw = (maxThreat + countBonus).coerceIn(5, 100)
                    if (topHazard?.severity == ThreatSeverity.ADVISORY) min(raw, 42) else raw
                }
                domain == ThreatDomain.SPACE_WEATHER && conditions?.kpIndex != null -> {
                    ((conditions.kpIndex / 9.0) * 30.0).roundToInt().coerceIn(4, 30)
                }
                domain == ThreatDomain.CBRN_AIR && conditions?.usAqi != null -> {
                    ((conditions.usAqi / 300.0) * 35.0).roundToInt().coerceIn(4, 35)
                }
                else -> 4
            }
            val severity = when {
                topHazard != null -> topHazard.severity
                domain == ThreatDomain.AGI_SI && (agiProgress?.horizonIndex ?: 0) >= 65 -> ThreatSeverity.MODERATE
                domain == ThreatDomain.AGI_SI && agiProgress != null -> ThreatSeverity.ADVISORY
                else -> ThreatSeverity.NORMAL
            }
            val headline = when {
                domain == ThreatDomain.AGI_SI && agiProgress != null -> agiProgress.summaryLabel
                topHazard != null -> topHazard.title
                domain == ThreatDomain.SPACE_WEATHER && conditions?.kpIndex != null ->
                    "Geomagnetic Kp ${"%.1f".format(conditions.kpIndex)} (Quiet)"
                domain == ThreatDomain.CBRN_AIR && conditions?.usAqi != null ->
                    "US AQI ${conditions.usAqi} • Nominal"
                else -> "Nominal • 0 alerts"
            }

            ThreatDomainSummary(
                domain = domain,
                threatValue = domainValue,
                severity = severity,
                activeCount = if (domain == ThreatDomain.AGI_SI && agiProgress != null) {
                    maxOf(matching.size, agiProgress.forecasts.size)
                } else {
                    matching.size
                },
                headline = headline
            )
        }
    }

    fun isImmediateSirenCandidate(
        event: HazardEvent,
        minThreatValue: Int,
        radiusKm: Int
    ): Boolean {
        if (event.threatValue < minThreatValue) return false
        if (event.severity.rank < ThreatSeverity.MODERATE.rank) return false
        val isLocal = event.distanceKm == null || event.distanceKm <= radiusKm.toDouble()
        if (!isLocal) return false
        return when (event.category) {
            HazardCategory.AGI_FRONTIER -> event.threatValue >= 75
            HazardCategory.CYBER_OUTAGE -> event.severity == ThreatSeverity.CRITICAL
            HazardCategory.SPACE_WEATHER -> event.severity == ThreatSeverity.CRITICAL
            HazardCategory.CONFLICT_UNREST -> event.severity.rank >= ThreatSeverity.HIGH.rank
            else -> true
        }
    }

    fun assessOverall(hazards: List<HazardEvent>): Pair<ThreatSeverity, Int> {
        if (hazards.isEmpty()) return ThreatSeverity.NORMAL to 6

        val (globalHazards, localHazards) = hazards.partition { isGlobalBackgroundFeed(it) }

        val localMaxSeverity = localHazards.maxByOrNull { it.severity.rank }?.severity ?: ThreatSeverity.NORMAL
        val globalMaxSeverity = globalHazards.maxByOrNull { it.severity.rank }?.severity ?: ThreatSeverity.NORMAL
        val effectiveGlobalSeverity = when {
            globalMaxSeverity == ThreatSeverity.CRITICAL -> ThreatSeverity.MODERATE
            globalHazards.isNotEmpty() -> ThreatSeverity.ADVISORY
            else -> ThreatSeverity.NORMAL
        }
        val overallSeverity = if (localMaxSeverity.rank >= effectiveGlobalSeverity.rank) {
            localMaxSeverity
        } else {
            effectiveGlobalSeverity
        }

        val resolvedTv: (HazardEvent) -> Int = { h ->
            h.threatValue.takeIf { it > 0 } ?: computeHazardThreatValue(h)
        }

        if (localHazards.isEmpty()) {
            val topGlobal = globalHazards.maxOf(resolvedTv)
            val cap = if (globalMaxSeverity == ThreatSeverity.CRITICAL) 55 else 34
            val score = min(cap, (topGlobal * 0.58).roundToInt().coerceAtLeast(10))
            return overallSeverity to score
        }

        val sortedLocal = localHazards.sortedByDescending(resolvedTv)
        val topLocal = resolvedTv(sortedLocal.first())
        val secondaryLocalBonus = min(
            12,
            sortedLocal.drop(1).take(4).sumOf { (resolvedTv(it) * 0.08).roundToInt() }
        )
        val topGlobal = globalHazards.maxOfOrNull(resolvedTv) ?: 0
        val globalAmbientBonus = min(6, (topGlobal * 0.12).roundToInt())

        val rawScore = (topLocal + secondaryLocalBonus + globalAmbientBonus).coerceIn(10, 100)
        val calibratedScore = if (overallSeverity == ThreatSeverity.ADVISORY) {
            min(rawScore, 42)
        } else {
            rawScore
        }
        return overallSeverity to calibratedScore
    }
}
