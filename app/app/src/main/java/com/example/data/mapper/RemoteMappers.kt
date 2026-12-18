package com.example.data.mapper

import com.example.data.local.CachedHazardEntity
import com.example.data.remote.dto.CisaVulnerabilityDto
import com.example.data.remote.dto.EonetEventDto
import com.example.data.remote.dto.FaaTfrFeatureDto
import com.example.data.remote.dto.GdeltArticleDto
import com.example.data.remote.dto.GeocodingResultDto
import com.example.data.remote.dto.HuggingFaceModelDto
import com.example.data.remote.dto.ManifoldMarketDto
import com.example.data.remote.dto.NwsFeatureDto
import com.example.data.remote.dto.NwsObservationPropertiesDto
import com.example.data.remote.dto.OpenMeteoAirQualityResponse
import com.example.data.remote.dto.OpenMeteoForecastResponse
import com.example.data.remote.dto.StatuspageIncidentDto
import com.example.data.remote.dto.SwpcAlertDto
import com.example.data.remote.dto.UsgsFeatureDto
import com.example.domain.model.AgiMarketForecast
import com.example.domain.model.AgiPaperSignal
import com.example.domain.model.AgiProgressReport
import com.example.domain.model.DailyConditionPoint
import com.example.domain.model.FrontierModelSignal
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.HourlyConditionPoint
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.ThreatSeverity
import com.example.domain.util.GeoMath
import com.example.domain.util.ThreatAssessor
import com.squareup.moshi.Moshi
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ln
import kotlin.math.roundToInt

object RemoteMappers {
    private val genericJsonAdapter = Moshi.Builder().build().adapter(Any::class.java)

    fun mapConditions(
        forecast: OpenMeteoForecastResponse?,
        airQuality: OpenMeteoAirQualityResponse?,
        kpIndex: Double?,
        fetchedAtMs: Long
    ): LocalConditions? {
        val cur = forecast?.current ?: return null
        val aq = airQuality?.current
        val hourly = forecast.hourly
        val times = hourly?.time.orEmpty()
        val temps = hourly?.temperature2m.orEmpty()
        val precipProbs = hourly?.precipitationProbability.orEmpty()
        val winds = hourly?.windSpeed10m.orEmpty()
        val codes = hourly?.weatherCode.orEmpty()
        val visibilities = hourly?.visibility.orEmpty()
        val uvs = hourly?.uvIndex.orEmpty()
        val clouds = hourly?.cloudCover.orEmpty()

        val hourlyPoints = times.indices.take(12).map { i ->
            val iso = times[i]
            val hourLabel = iso.substringAfter("T", iso).take(5)
            HourlyConditionPoint(
                timeIso = iso,
                hourLabel = hourLabel,
                temperatureC = temps.getOrNull(i) ?: cur.temperature2m ?: 0.0,
                precipitationProbability = precipProbs.getOrNull(i) ?: 0,
                windSpeedKmh = winds.getOrNull(i) ?: 0.0,
                weatherCode = codes.getOrNull(i) ?: (cur.weatherCode ?: 0),
                uvIndex = uvs.getOrNull(i),
                cloudCoverPercent = clouds.getOrNull(i)
            )
        }

        val currentVisibility = visibilities.firstOrNull()
        val currentUv = aq?.uvIndex ?: uvs.firstOrNull()

        val daily = forecast.daily
        val dailyDates = daily?.time.orEmpty()
        val dailyCodes = daily?.weatherCode.orEmpty()
        val dailyMax = daily?.temperature2mMax.orEmpty()
        val dailyMin = daily?.temperature2mMin.orEmpty()
        val dailySunrise = daily?.sunrise.orEmpty()
        val dailySunset = daily?.sunset.orEmpty()
        val dailyUv = daily?.uvIndexMax.orEmpty()
        val dailyPrecip = daily?.precipitationProbabilityMax.orEmpty()

        val dailyPoints = dailyDates.indices.take(4).map { i ->
            val dateStr = dailyDates[i]
            DailyConditionPoint(
                dateIso = dateStr,
                dayLabel = if (i == 0) "Today" else formatDayLabel(dateStr),
                weatherCode = dailyCodes.getOrNull(i) ?: (cur.weatherCode ?: 0),
                tempMaxC = dailyMax.getOrNull(i) ?: (cur.temperature2m ?: 0.0),
                tempMinC = dailyMin.getOrNull(i) ?: (cur.temperature2m ?: 0.0),
                precipProbMax = dailyPrecip.getOrNull(i) ?: 0,
                uvMax = dailyUv.getOrNull(i),
                sunriseIso = dailySunrise.getOrNull(i),
                sunsetIso = dailySunset.getOrNull(i)
            )
        }

        return LocalConditions(
            temperatureC = cur.temperature2m ?: 0.0,
            apparentTemperatureC = cur.apparentTemperature ?: (cur.temperature2m ?: 0.0),
            dewPointC = cur.dewPoint2m,
            humidityPercent = cur.relativeHumidity2m ?: 0,
            windSpeedKmh = cur.windSpeed10m ?: 0.0,
            windGustsKmh = cur.windGusts10m ?: (cur.windSpeed10m ?: 0.0),
            windDirectionDeg = cur.windDirection10m ?: 0,
            precipitationMm = cur.precipitation ?: 0.0,
            precipitationRateMmH = cur.precipitation?.let { mm ->
                mm * 3600.0 / (cur.interval?.takeIf { it > 0 } ?: 900)
            },
            cloudCoverPercent = cur.cloudCover ?: 0,
            pressureHpa = cur.pressureMsl ?: cur.surfacePressure ?: 1013.25,
            visibilityMeters = currentVisibility,
            weatherCode = cur.weatherCode ?: 0,
            isDay = (cur.isDay ?: 1) == 1,
            uvIndex = currentUv,
            elevationMeters = forecast.elevation,
            utcOffsetSeconds = forecast.utcOffsetSeconds,
            sunriseIso = dailySunrise.firstOrNull(),
            sunsetIso = dailySunset.firstOrNull(),
            sunriseScheduleIsos = dailySunrise.filterNotNull(),
            sunsetScheduleIsos = dailySunset.filterNotNull(),
            usAqi = aq?.usAqi,
            euAqi = aq?.europeanAqi,
            pm25 = aq?.pm25,
            pm10 = aq?.pm10,
            ozone = aq?.ozone,
            carbonMonoxide = aq?.carbonMonoxide,
            dust = aq?.dust,
            kpIndex = kpIndex,
            hourlyForecast = hourlyPoints,
            dailyForecast = dailyPoints,
            fetchedAtEpochMs = fetchedAtMs
        )
    }

    private fun formatDayLabel(dateIso: String): String {
        val parsed = parseDatePatterns(dateIso, listOf("yyyy-MM-dd")) ?: return dateIso.takeLast(5)
        val sdf = SimpleDateFormat("EEE", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(java.util.Date(parsed))
    }

    fun extractLatestKpIndex(rows: List<List<Any?>>?): Double? {
        if (rows.isNullOrEmpty() || rows.size < 2) return null
        for (i in rows.lastIndex downTo 1) {
            val row = rows[i]
            val kpVal = row.getOrNull(1)?.toString()?.toDoubleOrNull()
            if (kpVal != null) return kpVal
        }
        return null
    }

    fun extractLatestKpIndexFromJson(rawJson: String?): Double? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val parsed = genericJsonAdapter.fromJson(rawJson) as? List<*> ?: return@runCatching null
            for (i in parsed.lastIndex downTo 0) {
                when (val item = parsed[i]) {
                    is Map<*, *> -> {
                        val kpRaw = item["Kp"] ?: item["kp"] ?: item["kp_index"]
                        val kpVal = when (kpRaw) {
                            is Number -> kpRaw.toDouble()
                            is String -> kpRaw.toDoubleOrNull()
                            else -> null
                        }
                        if (kpVal != null) return@runCatching kpVal
                    }
                    is List<*> -> {
                        if (i == 0) continue
                        val kpVal = item.getOrNull(1)?.toString()?.toDoubleOrNull()
                        if (kpVal != null) return@runCatching kpVal
                    }
                }
            }
            null
        }.getOrNull()
    }

    fun mapSwpcAlert(alert: SwpcAlertDto): HazardEvent? {
        val msg = alert.message?.trim() ?: return null
        val productId = alert.productId.orEmpty()
        val lines = msg.lines().map { it.trim() }.filter { it.isNotBlank() }

        val alertLine = lines.firstOrNull {
            it.startsWith("WARNING:", ignoreCase = true) ||
                it.startsWith("ALERT:", ignoreCase = true) ||
                it.startsWith("WATCH:", ignoreCase = true) ||
                it.startsWith("SUMMARY:", ignoreCase = true)
        } ?: lines.drop(2).firstOrNull() ?: "Space Weather Bulletin ($productId)"

        val isGeomagnetic = msg.contains("Geomagnetic", ignoreCase = true) || msg.contains("K-index", ignoreCase = true)
        val isRadio = msg.contains("Radio Blackout", ignoreCase = true) || msg.contains("X-ray", ignoreCase = true)
        val isRadiation = msg.contains("Proton", ignoreCase = true) || msg.contains("Radiation", ignoreCase = true)

        val severity = when {
            msg.contains("G4", true) || msg.contains("G5", true) ||
                msg.contains("S4", true) || msg.contains("R4", true) ||
                msg.contains("X-class", true) || msg.contains("K-index of 8", true) ||
                msg.contains("K-index of 9", true) -> ThreatSeverity.CRITICAL
            msg.contains("G3", true) || msg.contains("S3", true) ||
                msg.contains("R3", true) || msg.contains("K-index of 7", true) -> ThreatSeverity.HIGH
            msg.contains("G2", true) || msg.contains("S2", true) ||
                msg.contains("R2", true) || msg.contains("K-index of 6", true) ||
                msg.contains("WARNING:", true) -> ThreatSeverity.MODERATE
            else -> ThreatSeverity.ADVISORY
        }

        val metric = when {
            isGeomagnetic -> Regex("K-index of (\\d+)").find(msg)?.let { "Kp ${it.groupValues[1]}" } ?: "Magnetosphere"
            isRadio -> "Solar Radio"
            isRadiation -> "Solar Proton"
            else -> productId.ifBlank { "Solar" }
        }

        val issued = parseDatePatterns(alert.issueDatetime, listOf("yyyy-MM-dd HH:mm:ss.SSS", "yyyy-MM-dd HH:mm:ss"))
            ?: System.currentTimeMillis()

        val base = HazardEvent(
            id = "swpc_${productId}_${alert.issueDatetime?.hashCode() ?: msg.hashCode()}",
            title = alertLine.removePrefix("ALERT:").removePrefix("WARNING:").removePrefix("WATCH:").trim(),
            headline = "NOAA Space Weather Prediction Center • $productId",
            description = msg.take(600),
            instruction = when {
                isGeomagnetic -> "Potential geomagnetic disturbance: high-latitude aurora, GPS scintillation, and HF radio/grid fluctuations possible."
                isRadio -> "Solar X-ray flare activity may cause temporary HF radio blackouts on the sunlit side of Earth."
                else -> "Elevated solar particle flux monitored by NOAA SWPC satellites."
            },
            category = HazardCategory.SPACE_WEATHER,
            severity = severity,
            sourceName = "NOAA SWPC",
            sourceUrl = "https://www.swpc.noaa.gov/",
            latitude = null,
            longitude = null,
            distanceKm = null,
            bearingDegrees = null,
            magnitudeOrMetric = metric,
            issuedAtEpochMs = issued,
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    fun mapCisaVulnerability(vuln: CisaVulnerabilityDto): HazardEvent? {
        val cve = vuln.cveId ?: return null
        val ransomware = vuln.knownRansomwareCampaignUse.equals("Known", ignoreCase = true)
        val severity = if (ransomware) ThreatSeverity.HIGH else ThreatSeverity.MODERATE
        val issued = parseDatePatterns(vuln.dateAdded, listOf("yyyy-MM-dd")) ?: System.currentTimeMillis()

        val base = HazardEvent(
            id = "cisa_$cve",
            title = "$cve: ${vuln.vendorProject.orEmpty()} ${vuln.product.orEmpty()}".trim(),
            headline = vuln.vulnerabilityName ?: "Known Exploited Vulnerability",
            description = vuln.shortDescription ?: "Actively exploited software vulnerability cataloged by CISA.",
            instruction = vuln.requiredAction ?: "Apply vendor security updates and mitigations immediately.",
            category = HazardCategory.CYBER_OUTAGE,
            severity = severity,
            sourceName = "CISA KEV",
            sourceUrl = "https://www.cisa.gov/known-exploited-vulnerabilities-catalog",
            latitude = null,
            longitude = null,
            distanceKm = null,
            bearingDegrees = null,
            magnitudeOrMetric = if (ransomware) "Ransomware" else "Exploited",
            issuedAtEpochMs = issued,
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    fun mapStatuspageIncident(
        providerName: String,
        dto: StatuspageIncidentDto,
        nowMs: Long
    ): HazardEvent? {
        val id = dto.id ?: return null
        val status = dto.status.orEmpty().lowercase(Locale.US)
        val impact = dto.impact.orEmpty().lowercase(Locale.US)
        val updatedMs = parseIso8601ToEpochMs(dto.updatedAt ?: dto.createdAt) ?: nowMs
        val isActive = status !in setOf("resolved", "postmortem")
        val isRecentMajor = (nowMs - updatedMs) <= 48 * 3_600_000L && impact in setOf("major", "critical")
        if (!isActive && !isRecentMajor) return null

        val severity = if (!isActive) {
            ThreatSeverity.ADVISORY
        } else {
            when (impact) {
                "critical" -> ThreatSeverity.CRITICAL
                "major" -> ThreatSeverity.HIGH
                "minor" -> ThreatSeverity.MODERATE
                else -> ThreatSeverity.ADVISORY
            }
        }
        val latestNote = dto.incidentUpdates?.firstOrNull()?.body
            ?: "Status: ${dto.status ?: "investigating"}."
        val titlePrefix = if (isActive) "$providerName Outage" else "$providerName Resolved"
        val metricLabel = if (isActive) {
            impact.uppercase(Locale.US).ifBlank { "OUTAGE" }
        } else {
            "RESOLVED"
        }

        val base = HazardEvent(
            id = "outage_${providerName.lowercase(Locale.US)}_$id",
            title = "$titlePrefix: ${dto.name ?: "Service Incident"}",
            headline = "Infrastructure status: ${status.replaceFirstChar { it.uppercase() }} (${impact.uppercase(Locale.US)})",
            description = latestNote,
            instruction = if (isActive) {
                "Monitor dependent cloud, DNS, or developer workflows for degraded connectivity."
            } else {
                "Incident marked resolved by $providerName. Review post-incident notes if services were affected."
            },
            category = HazardCategory.CYBER_OUTAGE,
            severity = severity,
            sourceName = "$providerName Status",
            sourceUrl = dto.shortlink,
            latitude = null,
            longitude = null,
            distanceKm = null,
            bearingDegrees = null,
            magnitudeOrMetric = metricLabel,
            issuedAtEpochMs = updatedMs,
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    fun mapGdeltArticle(article: GdeltArticleDto): HazardEvent? {
        val title = article.title?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val lower = title.lowercase(Locale.US)
        val isPublicSafety = lower.contains("amber alert") ||
            lower.contains("evacuation") ||
            lower.contains("lockdown") ||
            lower.contains("emergency") ||
            lower.contains("shelter in place")

        val isHighIntensity = lower.contains("missile") ||
            lower.contains("airstrike") ||
            lower.contains("explosion") ||
            lower.contains("martial law") ||
            lower.contains("riot") ||
            lower.contains("shooting") ||
            lower.contains("attack")

        val severity = if (isHighIntensity) ThreatSeverity.HIGH else ThreatSeverity.MODERATE
        val issued = parseDatePatterns(article.seenDate, listOf("yyyyMMdd'T'HHmmss'Z'"))
            ?: System.currentTimeMillis()
        val country = article.sourceCountry?.takeIf { it.isNotBlank() } ?: "Global"
        val domain = article.domain ?: "GDELT Media"

        val base = HazardEvent(
            id = "gdelt_${(article.url ?: title).hashCode()}",
            title = title,
            headline = "$country • $domain",
            description = "Open-source global news & unrest signal indexed by the GDELT Project ($domain, $country).",
            instruction = "Cross-verify with local civil authorities and avoid congested or restricted corridors.",
            category = if (isPublicSafety) HazardCategory.PUBLIC_SAFETY else HazardCategory.CONFLICT_UNREST,
            severity = severity,
            sourceName = "GDELT 2.0",
            sourceUrl = article.url,
            latitude = null,
            longitude = null,
            distanceKm = null,
            bearingDegrees = null,
            magnitudeOrMetric = country.take(12),
            issuedAtEpochMs = issued,
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    fun mapUsgsEarthquake(
        feature: UsgsFeatureDto,
        userLat: Double,
        userLon: Double
    ): HazardEvent? {
        val props = feature.properties ?: return null
        val coords = feature.geometry?.coordinates ?: return null
        val lon = coords.getOrNull(0) ?: return null
        val lat = coords.getOrNull(1) ?: return null
        val depth = coords.getOrNull(2) ?: 0.0
        val mag = props.mag ?: return null
        val distanceKm = GeoMath.haversineDistanceKm(userLat, userLon, lat, lon)
        val bearing = GeoMath.bearingDegrees(userLat, userLon, lat, lon)

        val severity = when {
            mag >= 6.0 || props.tsunami == 1 -> ThreatSeverity.CRITICAL
            mag >= 5.0 || (mag >= 4.2 && distanceKm < 60.0) -> ThreatSeverity.HIGH
            mag >= 4.0 || (mag >= 3.5 && distanceKm <= 60.0) -> ThreatSeverity.MODERATE
            else -> ThreatSeverity.ADVISORY
        }

        val magStr = String.format(Locale.US, "M %.1f", mag)
        val tsunamiNote = if (props.tsunami == 1) " Tsunami watch triggered." else ""

        val base = HazardEvent(
            id = "usgs_${feature.id ?: "${lat}_${lon}_${props.time}"}",
            title = props.title ?: "$magStr Earthquake",
            headline = props.place ?: "Seismic event recorded",
            description = "Recorded at depth ${String.format(Locale.US, "%.1f", depth)} km, " +
                "${String.format(Locale.US, "%.0f", distanceKm)} km ${GeoMath.compassCardinal(bearing)} of your monitored point.$tsunamiNote",
            instruction = if (mag >= 4.5) {
                "Expect possible aftershocks. Inspect gas/water lines if strong shaking occurred and stay clear of damaged structures."
            } else {
                "Minor seismic activity detected on USGS network. No immediate structural action typically needed."
            },
            category = HazardCategory.SEISMIC,
            severity = severity,
            sourceName = "USGS Seismic",
            sourceUrl = props.url,
            latitude = lat,
            longitude = lon,
            distanceKm = distanceKm,
            bearingDegrees = bearing,
            magnitudeOrMetric = magStr,
            issuedAtEpochMs = props.time ?: System.currentTimeMillis(),
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    /**
     * Maps an NWS station observation (api.weather.gov/stations/{id}/observations/latest)
     * into LocalConditions. Returns null when temperature is missing or the observation
     * is 2 h old or older. Sunrise/sunset schedule, elevation, and timezone are carried
     * over from the last Open-Meteo conditions so sun events keep working.
     */
    fun mapNwsObservation(
        obs: NwsObservationPropertiesDto,
        airQuality: OpenMeteoAirQualityResponse?,
        kpIndex: Double?,
        carryOver: LocalConditions?,
        nowMs: Long
    ): LocalConditions? {
        val tempC = obs.temperature?.value ?: return null
        val observedMs = parseIso8601ToEpochMs(obs.timestamp) ?: return null
        if (nowMs - observedMs >= 2 * 3_600_000L) return null

        val aq = airQuality?.current
        val text = obs.textDescription.orEmpty().lowercase(Locale.US)
        val weatherCode = when {
            text.contains("thunder") -> 95
            text.contains("snow") || text.contains("sleet") -> 71
            text.contains("rain") || text.contains("drizzle") || text.contains("shower") -> 61
            text.contains("fog") || text.contains("haze") || text.contains("smoke") -> 45
            text.contains("overcast") || text.contains("cloudy") -> 3
            text.contains("partly") || text.contains("mostly") -> 2
            text.contains("clear") || text.contains("sunny") || text.contains("fair") -> 0
            else -> 3
        }
        val icon = obs.icon.orEmpty()
        val windSpeed = obs.windSpeed?.value

        return LocalConditions(
            temperatureC = tempC,
            apparentTemperatureC = obs.windChill?.value ?: obs.heatIndex?.value ?: tempC,
            dewPointC = obs.dewpoint?.value,
            humidityPercent = obs.relativeHumidity?.value?.roundToInt() ?: 0,
            windSpeedKmh = windSpeed ?: 0.0,
            windGustsKmh = obs.windGust?.value ?: windSpeed ?: 0.0,
            windDirectionDeg = obs.windDirection?.value?.roundToInt() ?: 0,
            precipitationMm = 0.0,
            cloudCoverPercent = 0,
            pressureHpa = obs.seaLevelPressure?.value?.div(100.0)
                ?: obs.barometricPressure?.value?.div(100.0)
                ?: carryOver?.pressureHpa
                ?: 1013.25,
            visibilityMeters = obs.visibility?.value,
            weatherCode = weatherCode,
            isDay = !icon.contains("/night/"),
            uvIndex = aq?.uvIndex,
            elevationMeters = carryOver?.elevationMeters,
            utcOffsetSeconds = carryOver?.utcOffsetSeconds,
            sunriseIso = carryOver?.sunriseIso,
            sunsetIso = carryOver?.sunsetIso,
            sunriseScheduleIsos = carryOver?.sunriseScheduleIsos.orEmpty(),
            sunsetScheduleIsos = carryOver?.sunsetScheduleIsos.orEmpty(),
            usAqi = aq?.usAqi,
            euAqi = aq?.europeanAqi,
            pm25 = aq?.pm25,
            pm10 = aq?.pm10,
            ozone = aq?.ozone,
            carbonMonoxide = aq?.carbonMonoxide,
            dust = aq?.dust,
            kpIndex = kpIndex,
            hourlyForecast = emptyList(),
            dailyForecast = carryOver?.dailyForecast.orEmpty(),
            fetchedAtEpochMs = observedMs
        )
    }

    fun mapNwsAlert(
        feature: NwsFeatureDto,
        userLat: Double,
        userLon: Double
    ): HazardEvent? = buildNwsHazard(feature, userLat, userLon, 0.0, null)

    /**
     * National / immediate-severity NWS alerts. Polygon features are located by
     * centroid + edge distance; features without geometry are kept only for genuinely
     * national-scope events (attack/missile/presidential/national keywords).
     */
    fun mapNwsRegionalAlert(
        feature: NwsFeatureDto,
        userLat: Double,
        userLon: Double,
        radiusKm: Int
    ): HazardEvent? {
        val coords = feature.geometry?.coordinates
        if (coords != null) {
            val (clat, clon, cradius) = GeoMath.polygonCentroidAndRadiusKm(coords) ?: return null
            val centroidDist = GeoMath.haversineDistanceKm(userLat, userLon, clat, clon)
            val edgeKm = maxOf(0.0, centroidDist - cradius)
            if (edgeKm > radiusKm.toDouble()) return null
            val bearing = GeoMath.bearingDegrees(userLat, userLon, clat, clon)
            return buildNwsHazard(feature, clat, clon, edgeKm, bearing)
        }
        val eventName = feature.properties?.event.orEmpty()
        val nationalScope = listOf("attack", "missile", "presidential", "national")
            .any { eventName.contains(it, ignoreCase = true) }
        if (!nationalScope) return null
        return buildNwsHazard(feature, null, null, null, null)
    }

    private fun buildNwsHazard(
        feature: NwsFeatureDto,
        latitude: Double?,
        longitude: Double?,
        distanceKm: Double?,
        bearingDegrees: Double?
    ): HazardEvent? {
        val p = feature.properties ?: return null
        val eventName = p.event ?: "Weather Alert"
        val severity = when (p.severity?.lowercase(Locale.US)) {
            "extreme" -> ThreatSeverity.CRITICAL
            "severe" -> ThreatSeverity.HIGH
            "moderate" -> ThreatSeverity.MODERATE
            "minor" -> ThreatSeverity.ADVISORY
            else -> ThreatSeverity.ADVISORY
        }

        val category = when {
            eventName.contains("Radiological", true) ||
                eventName.contains("Nuclear", true) ||
                eventName.contains("HazMat", true) ||
                eventName.contains("Hazardous Materials", true) ||
                eventName.contains("Chemical", true) ||
                eventName.contains("Biological", true) -> HazardCategory.CBRN_HAZMAT
            eventName.contains("Amber", true) ||
                eventName.contains("Child Abduction", true) ||
                eventName.contains("Civil Danger", true) ||
                eventName.contains("Civil Emergency", true) ||
                eventName.contains("Evacuation", true) ||
                eventName.contains("Law Enforcement", true) ||
                eventName.contains("911", true) ||
                eventName.contains("Local Area Emergency", true) -> HazardCategory.PUBLIC_SAFETY
            eventName.contains("Flood", ignoreCase = true) -> HazardCategory.FLOOD
            eventName.contains("Fire", ignoreCase = true) -> HazardCategory.WILDFIRE
            eventName.contains("Air", ignoreCase = true) -> HazardCategory.AIR_QUALITY
            eventName.contains("Tornado", ignoreCase = true) ||
                eventName.contains("Hurricane", ignoreCase = true) ||
                eventName.contains("Tropical", ignoreCase = true) -> HazardCategory.STORM
            else -> HazardCategory.WEATHER_ALERT
        }

        val issued = parseIso8601ToEpochMs(p.effective ?: p.sent) ?: System.currentTimeMillis()
        val expires = parseIso8601ToEpochMs(p.expires)

        val base = HazardEvent(
            id = "nws_${p.id ?: feature.id ?: eventName.hashCode()}",
            title = eventName,
            headline = p.headline ?: p.areaDesc ?: eventName,
            description = p.description?.trim() ?: "Active NWS/EAS advisory for ${p.areaDesc ?: "your area"}.",
            instruction = p.instruction?.trim(),
            category = category,
            severity = severity,
            sourceName = "NOAA / NWS",
            sourceUrl = p.id,
            latitude = latitude,
            longitude = longitude,
            distanceKm = distanceKm,
            bearingDegrees = bearingDegrees,
            magnitudeOrMetric = p.urgency ?: p.severity,
            issuedAtEpochMs = issued,
            expiresAtEpochMs = expires
        )
        val urgencyAdj = when (p.urgency?.lowercase(Locale.US)) {
            "immediate" -> 6
            "future" -> -6
            "past" -> -10
            else -> 0
        }
        val certaintyAdj = when (p.certainty?.lowercase(Locale.US)) {
            "observed" -> 6
            "possible" -> -6
            "unlikely" -> -12
            else -> 0
        }
        return base.copy(
            threatValue = (ThreatAssessor.computeHazardThreatValue(base) + urgencyAdj + certaintyAdj)
                .coerceIn(5, 100)
        )
    }

    fun mapEonetEvent(
        event: EonetEventDto,
        userLat: Double,
        userLon: Double,
        maxRadiusKm: Int
    ): HazardEvent? {
        val latestGeom = event.geometry?.lastOrNull() ?: return null
        val coords = extractEonetLatLon(latestGeom.coordinates) ?: return null
        val (lat, lon) = coords
        val distanceKm = GeoMath.haversineDistanceKm(userLat, userLon, lat, lon)

        if (distanceKm > maxRadiusKm.toDouble()) return null

        val bearing = GeoMath.bearingDegrees(userLat, userLon, lat, lon)
        val catTitle = event.categories?.firstOrNull()?.title.orEmpty()
        val catId = event.categories?.firstOrNull()?.id.orEmpty().lowercase(Locale.US)
        val rawTitle = event.title ?: catTitle.ifEmpty { "Natural Hazard" }
        val isPrescribedBurn = rawTitle.contains("Prescribed", ignoreCase = true) ||
            rawTitle.contains("Controlled Burn", ignoreCase = true) ||
            Regex("\\bRX\\b", RegexOption.IGNORE_CASE).containsMatchIn(rawTitle)

        val category = when {
            catId.contains("wildfire") || catTitle.contains("Wildfire", ignoreCase = true) -> HazardCategory.WILDFIRE
            catId.contains("storm") || catTitle.contains("Storm", ignoreCase = true) -> HazardCategory.STORM
            catId.contains("flood") || catTitle.contains("Flood", ignoreCase = true) -> HazardCategory.FLOOD
            catId.contains("volcano") || catId.contains("landslide") || catId.contains("earth") -> HazardCategory.VOLCANO_GEOPHYSICAL
            else -> HazardCategory.OTHER
        }

        val severity = when {
            isPrescribedBurn -> ThreatSeverity.ADVISORY
            distanceKm <= 40.0 -> ThreatSeverity.HIGH
            distanceKm <= 120.0 -> ThreatSeverity.MODERATE
            else -> ThreatSeverity.ADVISORY
        }

        val issued = parseIso8601ToEpochMs(latestGeom.date) ?: System.currentTimeMillis()
        val sourceUrl = event.sources?.firstOrNull()?.url ?: event.link
        val labelCategory = if (isPrescribedBurn) "Prescribed Burn" else catTitle.ifEmpty { "Environmental Event" }

        val base = HazardEvent(
            id = "eonet_${event.id ?: rawTitle.hashCode()}",
            title = rawTitle,
            headline = "$labelCategory • ${distanceKm.toInt()} km ${GeoMath.compassCardinal(bearing)}",
            description = event.description?.takeIf { it.isNotBlank() }
                ?: if (isPrescribedBurn) {
                    "Managed prescribed fire tracked by NASA EONET at ${GeoMath.formatCoordinates(lat, lon)}."
                } else {
                    "Tracked by NASA Earth Observatory Natural Event Tracker (EONET) at ${GeoMath.formatCoordinates(lat, lon)}."
                },
            instruction = when {
                isPrescribedBurn -> "Planned prescribed fire. Expect localized drift smoke downwind; no uncontrolled wildfire emergency indicated."
                category == HazardCategory.WILDFIRE -> "Monitor local evacuation zones and wind shifts; prepare for possible smoke and reduced air quality."
                category == HazardCategory.STORM -> "Track storm path updates and secure outdoor property."
                category == HazardCategory.FLOOD -> "Avoid low-lying roads and riverbanks near the affected basin."
                else -> "Maintain situational awareness and check local civil advisories."
            },
            category = category,
            severity = severity,
            sourceName = "NASA EONET",
            sourceUrl = sourceUrl,
            latitude = lat,
            longitude = lon,
            distanceKm = distanceKm,
            bearingDegrees = bearing,
            magnitudeOrMetric = if (isPrescribedBurn) "RX • ${distanceKm.toInt()} km" else "${distanceKm.toInt()} km",
            issuedAtEpochMs = issued,
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    /**
     * Maps one FAA TFR WFS feature to a HazardEvent. Returns null when the polygon's
     * edge is farther than radiusKm from the user. Severity is MODERATE when the user
     * is inside the restricted area, ADVISORY when merely within range.
     */
    fun mapFaaTfr(
        feature: FaaTfrFeatureDto,
        userLat: Double,
        userLon: Double,
        radiusKm: Int
    ): HazardEvent? {
        val (clat, clon, cradius) = GeoMath.polygonCentroidAndRadiusKm(feature.geometry?.coordinates)
            ?: return null
        val centroidDist = GeoMath.haversineDistanceKm(userLat, userLon, clat, clon)
        val edgeKm = maxOf(0.0, centroidDist - cradius)
        if (edgeKm > radiusKm.toDouble()) return null
        val bearing = GeoMath.bearingDegrees(userLat, userLon, clat, clon)
        val props = feature.properties

        val notamKey = props?.notamKey.orEmpty()
        val notamId = notamKey.substringBefore("-").ifBlank {
            props?.gid?.toString() ?: notamKey.ifBlank { "unknown" }
        }
        val legal = props?.legal.orEmpty().trim()
        val legalTitle = legal.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.lowercase(Locale.US).replaceFirstChar { it.uppercase(Locale.US) }
            }
            .ifBlank { "Flight Restriction" }
        val place = props?.title?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(
                props?.state?.takeIf { it.isNotBlank() },
                props?.cnsLocationId?.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            .ifBlank { "Restricted airspace" }
        val inside = edgeKm == 0.0
        val distanceLabel = if (inside) {
            "inside area"
        } else {
            "${edgeKm.toInt()} km ${GeoMath.compassCardinal(bearing)}"
        }

        val base = HazardEvent(
            id = "tfr_$notamId",
            title = "FAA TFR: $legalTitle",
            headline = "$place • $distanceLabel",
            description = "Temporary Flight Restriction ${notamKey.ifBlank { notamId }} covering $place.",
            instruction = "Aircraft and drone operations are restricted in this area. Check https://tfr.faa.gov/ before flying.",
            category = HazardCategory.AIRSPACE,
            severity = if (inside) ThreatSeverity.MODERATE else ThreatSeverity.ADVISORY,
            sourceName = "FAA TFR",
            sourceUrl = "https://tfr.faa.gov/",
            latitude = clat,
            longitude = clon,
            distanceKm = edgeKm,
            bearingDegrees = bearing,
            magnitudeOrMetric = legal.takeIf { it.isNotBlank() },
            issuedAtEpochMs = System.currentTimeMillis(),
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }

    /**
     * One NOTAM can span several TFR polygons; keep only the nearest feature per NOTAM id.
     */
    fun collapseToNearestPerId(events: List<HazardEvent>): List<HazardEvent> =
        events.groupBy { it.id }
            .map { (_, group) ->
                group.minByOrNull { it.distanceKm ?: Double.MAX_VALUE } ?: group.first()
            }

    fun mapGeocodingResult(dto: GeocodingResultDto): LocationPoint? {
        val lat = dto.latitude ?: return null
        val lon = dto.longitude ?: return null
        val name = dto.name ?: return null
        val admin = listOfNotNull(dto.admin1, dto.country).joinToString(", ")
        return LocationPoint(
            latitude = lat,
            longitude = lon,
            displayName = name,
            adminArea = admin,
            countryCode = dto.countryCode.orEmpty(),
            isDeviceGps = false
        )
    }

    fun mapManifoldMarket(dto: ManifoldMarketDto): AgiMarketForecast? {
        val id = dto.id?.takeIf { it.isNotBlank() } ?: return null
        val question = dto.question?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val prob = dto.probability ?: return null
        if (dto.outcomeType != null && !dto.outcomeType.equals("BINARY", ignoreCase = true)) {
            return null
        }
        val lower = question.lowercase(Locale.US)
        val relevant = lower.contains("agi") ||
            lower.contains("superintelligence") ||
            lower.contains("artificial general") ||
            lower.contains("asi") ||
            lower.contains("singularity") ||
            lower.contains("ai")
        if (!relevant) return null

        return AgiMarketForecast(
            id = id,
            question = question,
            probabilityPercent = (prob * 100.0).coerceIn(0.0, 100.0),
            bettorCount = dto.uniqueBettorCount ?: 0,
            url = dto.url?.takeIf { it.isNotBlank() } ?: "https://manifold.markets/"
        )
    }

    fun mapHuggingFaceModel(dto: HuggingFaceModelDto): FrontierModelSignal? {
        val modelId = dto.id?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return FrontierModelSignal(
            modelId = modelId,
            likes = dto.likes ?: 0,
            trendingScore = dto.trendingScore?.roundToInt() ?: 0,
            downloads = dto.downloads ?: 0L,
            url = "https://huggingface.co/$modelId"
        )
    }

    fun parseArxivAtomXml(xml: String): Pair<Int, List<AgiPaperSignal>> {
        if (xml.isBlank()) return 0 to emptyList()
        val papers = mutableListOf<AgiPaperSignal>()
        var totalResults = 0

        try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = false
            }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var inEntry = false
            var inAuthor = false
            var currentId = ""
            var currentTitle = ""
            var currentSummary = ""
            var currentPublished = ""
            val currentAuthors = mutableListOf<String>()

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty()
                        when {
                            tag.equals("opensearch:totalResults", true) || tag.equals("totalResults", true) -> {
                                totalResults = parser.nextText().trim().toIntOrNull() ?: totalResults
                            }
                            tag.equals("entry", true) -> {
                                inEntry = true
                                currentId = ""
                                currentTitle = ""
                                currentSummary = ""
                                currentPublished = ""
                                currentAuthors.clear()
                            }
                            inEntry && tag.equals("author", true) -> {
                                inAuthor = true
                            }
                            inEntry && inAuthor && tag.equals("name", true) -> {
                                parser.nextText().trim().takeIf { it.isNotBlank() }?.let {
                                    currentAuthors += it
                                }
                            }
                            inEntry && tag.equals("id", true) -> {
                                currentId = parser.nextText().trim()
                            }
                            inEntry && tag.equals("title", true) -> {
                                currentTitle = parser.nextText().replace(Regex("\\s+"), " ").trim()
                            }
                            inEntry && tag.equals("summary", true) -> {
                                currentSummary = parser.nextText().replace(Regex("\\s+"), " ").trim()
                            }
                            inEntry && tag.equals("published", true) -> {
                                currentPublished = parser.nextText().trim().take(10)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty()
                        if (tag.equals("author", true)) {
                            inAuthor = false
                        } else if (tag.equals("entry", true) && inEntry) {
                            inEntry = false
                            if (currentTitle.isNotBlank() && currentId.isNotBlank()) {
                                val authorsSummary = when {
                                    currentAuthors.isEmpty() -> "arXiv preprint"
                                    currentAuthors.size <= 2 -> currentAuthors.joinToString(", ")
                                    else -> "${currentAuthors.take(2).joinToString(", ")} +${currentAuthors.size - 2}"
                                }
                                papers += AgiPaperSignal(
                                    id = currentId,
                                    title = currentTitle,
                                    summary = currentSummary.take(280),
                                    publishedDate = currentPublished.ifBlank { "Recent" },
                                    authors = authorsSummary,
                                    url = currentId.replace("http://", "https://")
                                )
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
        }
        return maxOf(totalResults, papers.size) to papers
    }

    fun buildAgiProgressReport(
        forecasts: List<AgiMarketForecast>,
        trendingModels: List<FrontierModelSignal>,
        totalResearchSignals: Int,
        papers: List<AgiPaperSignal>,
        fetchedAtEpochMs: Long
    ): AgiProgressReport? {
        if (forecasts.isEmpty() && trendingModels.isEmpty() && papers.isEmpty()) return null

        val sortedForecasts = forecasts
            .distinctBy { it.id }
            .sortedByDescending { it.bettorCount }
            .take(8)

        val nearTermList = sortedForecasts.filter {
            val q = it.question.lowercase(Locale.US)
            q.contains("2026") || q.contains("2027") || q.contains("2028") || q.contains("2029")
        }
        val siList = sortedForecasts.filter {
            val q = it.question.lowercase(Locale.US)
            q.contains("superintelligence") || q.contains("asi") || q.contains("2030")
        }

        val nearTermProb = (nearTermList.takeIf { it.isNotEmpty() } ?: sortedForecasts)
            .map { it.probabilityPercent }
            .takeIf { it.isNotEmpty() }
            ?.average()

        val siProb = (siList.takeIf { it.isNotEmpty() } ?: sortedForecasts)
            .map { it.probabilityPercent }
            .takeIf { it.isNotEmpty() }
            ?.average()

        val marketScore = if (sortedForecasts.isNotEmpty()) {
            (sortedForecasts.take(6).map { it.probabilityPercent }.average() / 100.0 * 60.0)
                .coerceIn(0.0, 60.0)
        } else {
            0.0
        }

        val modelScore = if (trendingModels.isNotEmpty()) {
            val avgTrend = trendingModels.take(6).map { it.trendingScore.coerceIn(0, 100) }.average()
            (avgTrend / 100.0 * 20.0).coerceIn(2.0, 20.0)
        } else {
            0.0
        }

        val paperScore = if (totalResearchSignals > 0) {
            (ln(totalResearchSignals.toDouble() + 1.0) / ln(5000.0) * 20.0).coerceIn(2.0, 20.0)
        } else {
            0.0
        }

        val horizonIndex = (marketScore + modelScore + paperScore).roundToInt().coerceIn(5, 100)
        val summaryLabel = buildString {
            append("Horizon ")
            append(horizonIndex)
            append("/100")
            if (nearTermProb != null) {
                append(" • ")
                append(nearTermProb.roundToInt())
                append("% AGI odds")
            } else if (trendingModels.isNotEmpty()) {
                append(" • ")
                append(trendingModels.size)
                append(" frontier models")
            }
        }

        return AgiProgressReport(
            horizonIndex = horizonIndex,
            summaryLabel = summaryLabel,
            nearTermAgiProbPercent = nearTermProb,
            midTermSiProbPercent = siProb,
            totalResearchSignals = totalResearchSignals,
            forecasts = sortedForecasts,
            trendingModels = trendingModels.take(6),
            papers = papers.take(6),
            fetchedAtEpochMs = fetchedAtEpochMs
        )
    }

    fun HazardEvent.toEntity(cachedAtMs: Long) = CachedHazardEntity(
        id = id,
        title = title,
        headline = headline,
        description = description,
        instruction = instruction,
        categoryName = category.name,
        severityName = severity.name,
        sourceName = sourceName,
        sourceUrl = sourceUrl,
        latitude = latitude,
        longitude = longitude,
        distanceKm = distanceKm,
        bearingDegrees = bearingDegrees,
        magnitudeOrMetric = magnitudeOrMetric,
        threatValue = threatValue,
        issuedAtEpochMs = issuedAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        cachedAtEpochMs = cachedAtMs
    )

    fun CachedHazardEntity.toDomain() = HazardEvent(
        id = id,
        title = title,
        headline = headline,
        description = description,
        instruction = instruction,
        category = runCatching { HazardCategory.valueOf(categoryName) }.getOrDefault(HazardCategory.OTHER),
        severity = runCatching { ThreatSeverity.valueOf(severityName) }.getOrDefault(ThreatSeverity.ADVISORY),
        sourceName = sourceName,
        sourceUrl = sourceUrl,
        latitude = latitude,
        longitude = longitude,
        distanceKm = distanceKm,
        bearingDegrees = bearingDegrees,
        magnitudeOrMetric = magnitudeOrMetric,
        threatValue = threatValue,
        issuedAtEpochMs = issuedAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs
    )

    private fun extractEonetLatLon(raw: Any?): Pair<Double, Double>? {
        val list = raw as? List<*> ?: return null
        if (list.size >= 2 && list[0] is Number && list[1] is Number) {
            val lon = (list[0] as Number).toDouble()
            val lat = (list[1] as Number).toDouble()
            return lat to lon
        }
        val firstRing = list.firstOrNull() as? List<*> ?: return null
        val firstPoint = firstRing.firstOrNull() as? List<*> ?: return null
        if (firstPoint.size >= 2 && firstPoint[0] is Number && firstPoint[1] is Number) {
            val lon = (firstPoint[0] as Number).toDouble()
            val lat = (firstPoint[1] as Number).toDouble()
            return lat to lon
        }
        return null
    }

    private fun parseIso8601ToEpochMs(iso: String?): Long? {
        return parseDatePatterns(
            iso,
            listOf(
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss"
            )
        )
    }

    private fun parseDatePatterns(raw: String?, patterns: List<String>): Long? {
        if (raw.isNullOrBlank()) return null
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
