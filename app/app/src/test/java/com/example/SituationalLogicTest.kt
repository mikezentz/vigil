package com.example

import com.example.data.bluetooth.TrackerCorrelationEngine
import com.example.data.mapper.RemoteMappers
import com.example.data.reference.FieldReferenceData
import com.example.data.watch.GarminWatchBridgeServer
import com.example.data.watch.GarminWatchPayloadBuilder
import com.example.data.remote.dto.CisaVulnerabilityDto
import com.example.data.remote.dto.EonetCategoryDto
import com.example.data.remote.dto.EonetEventDto
import com.example.data.remote.dto.EonetGeometryDto
import com.example.data.remote.dto.GdeltArticleDto
import com.example.data.remote.dto.HuggingFaceModelDto
import com.example.data.remote.dto.ManifoldMarketDto
import com.example.data.remote.dto.NwsAlertPropertiesDto
import com.example.data.remote.dto.NwsFeatureDto
import com.example.data.remote.dto.StatuspageIncidentDto
import com.example.data.remote.dto.SwpcAlertDto
import com.example.data.remote.dto.UsgsFeatureDto
import com.example.data.remote.dto.UsgsGeometryDto
import com.example.data.remote.dto.UsgsPropertiesDto
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.ReferenceSection
import com.example.domain.model.ThreatDomain
import com.example.domain.model.ThreatSeverity
import com.example.domain.model.TrackerRule
import com.example.domain.model.TrackerTrustStatus
import com.example.domain.util.GeoMath
import com.example.domain.util.PrivacyRequestSanitizer
import com.example.domain.util.SlippyTileMath
import com.example.domain.util.SunEventHelper
import com.example.domain.util.ThreatAssessor
import com.example.domain.util.UnitFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.UUID

class SituationalLogicTest {

    @Test
    fun `haversine distance between San Francisco and Oakland is approximately 13 km`() {
        val dist = GeoMath.haversineDistanceKm(37.7749, -122.4194, 37.8044, -122.2712)
        assertTrue("Expected ~13.4 km, got $dist", dist in 12.0..15.0)
    }

    @Test
    fun `bearing and compass cardinal identify due east`() {
        val bearing = GeoMath.bearingDegrees(0.0, 0.0, 0.0, 1.0)
        assertEquals("E", GeoMath.compassCardinal(bearing))
    }

    @Test
    fun `threat assessor synthesizes high AQI, CO plume, and gust hazards`() {
        val conditions = LocalConditions(
            temperatureC = 22.0,
            apparentTemperatureC = 22.0,
            humidityPercent = 40,
            windSpeedKmh = 35.0,
            windGustsKmh = 72.0,
            windDirectionDeg = 270,
            precipitationMm = 0.0,
            cloudCoverPercent = 20,
            pressureHpa = 1008.0,
            visibilityMeters = 900.0,
            weatherCode = 2,
            isDay = true,
            uvIndex = 9.2,
            usAqi = 165,
            euAqi = 90,
            pm25 = 82.5,
            pm10 = 110.0,
            ozone = 55.0,
            carbonMonoxide = 1400.0,
            dust = 15.0,
            kpIndex = 4.5,
            hourlyForecast = emptyList(),
            fetchedAtEpochMs = 1_000L
        )

        val hazards = ThreatAssessor.synthesizeEnvironmentalHazards(conditions, 37.77, -122.42, 1_000L)
            .map { it.copy(threatValue = ThreatAssessor.computeHazardThreatValue(it)) }
        assertEquals(5, hazards.size)
        assertTrue(hazards.any { it.category == HazardCategory.AIR_QUALITY && it.severity == ThreatSeverity.HIGH })
        assertTrue(hazards.any { it.category == HazardCategory.CBRN_HAZMAT })
        val (overall, score) = ThreatAssessor.assessOverall(hazards)
        assertEquals(ThreatSeverity.HIGH, overall)
        assertTrue(score >= 60)

        val domains = ThreatAssessor.buildDomainSummaries(hazards, conditions)
        assertEquals(ThreatDomain.entries.size, domains.size)
        val cbrnDomain = domains.first { it.domain == ThreatDomain.CBRN_AIR }
        assertTrue(cbrnDomain.threatValue >= 50)
    }

    @Test
    fun `usgs mapper parses magnitude, distance, and severity`() {
        val dto = UsgsFeatureDto(
            id = "nc123",
            properties = UsgsPropertiesDto(
                mag = 4.6,
                place = "12 km E of Berkeley, CA",
                time = 1_700_000_000_000L,
                tsunami = 0,
                title = "M 4.6 - 12 km E of Berkeley, CA"
            ),
            geometry = UsgsGeometryDto(coordinates = listOf(-122.15, 37.87, 9.4))
        )
        val mapped = RemoteMappers.mapUsgsEarthquake(dto, 37.7749, -122.4194)
        assertNotNull(mapped)
        assertEquals(HazardCategory.SEISMIC, mapped!!.category)
        assertEquals(ThreatSeverity.HIGH, mapped.severity)
        assertEquals("M 4.6", mapped.magnitudeOrMetric)
        assertTrue(mapped.threatValue > 60)
    }

    @Test
    fun `nws mapper classifies CBRN radiological and AMBER alerts accurately`() {
        val rad = NwsFeatureDto(
            id = "nws-rad",
            properties = NwsAlertPropertiesDto(
                event = "Radiological Hazard Warning",
                severity = "Extreme",
                urgency = "Immediate"
            )
        )
        val amber = NwsFeatureDto(
            id = "nws-amber",
            properties = NwsAlertPropertiesDto(
                event = "Child Abduction Emergency",
                severity = "Severe",
                urgency = "Immediate"
            )
        )
        val mappedRad = RemoteMappers.mapNwsAlert(rad, 29.76, -95.36)!!
        val mappedAmber = RemoteMappers.mapNwsAlert(amber, 29.76, -95.36)!!

        assertEquals(HazardCategory.CBRN_HAZMAT, mappedRad.category)
        assertEquals(ThreatSeverity.CRITICAL, mappedRad.severity)
        assertEquals(HazardCategory.PUBLIC_SAFETY, mappedAmber.category)
        assertEquals(ThreatSeverity.HIGH, mappedAmber.severity)
    }

    @Test
    fun `swpc, cisa, statuspage, gdelt, and eonet mappers produce valid threat values`() {
        val kp = RemoteMappers.extractLatestKpIndex(
            listOf(listOf("time", "Kp"), listOf("2026-12-15", "6.33"))
        )
        assertEquals(6.33, kp!!, 0.01)

        val spaceAlert = RemoteMappers.mapSwpcAlert(
            SwpcAlertDto(
                productId = "K06W",
                issueDatetime = "2026-12-15 10:00:00.000",
                message = "WARNING: Geomagnetic K-index of 6 expected (G2 Storm)"
            )
        )!!
        assertEquals(HazardCategory.SPACE_WEATHER, spaceAlert.category)
        assertEquals(ThreatSeverity.MODERATE, spaceAlert.severity)

        val cve = RemoteMappers.mapCisaVulnerability(
            CisaVulnerabilityDto(
                cveId = "CVE-2026-0001",
                vendorProject = "Example",
                product = "Gateway",
                vulnerabilityName = "Remote Code Execution",
                dateAdded = "2026-12-14",
                knownRansomwareCampaignUse = "Known"
            )
        )!!
        assertEquals(HazardCategory.CYBER_OUTAGE, cve.category)
        assertEquals(ThreatSeverity.HIGH, cve.severity)

        val outage = RemoteMappers.mapStatuspageIncident(
            "Cloudflare",
            StatuspageIncidentDto(
                id = "inc-1",
                name = "Global Edge Routing Degradation",
                status = "investigating",
                impact = "major"
            ),
            nowMs = 10_000L
        )!!
        assertEquals(HazardCategory.CYBER_OUTAGE, outage.category)
        assertEquals(ThreatSeverity.HIGH, outage.severity)

        val gdelt = RemoteMappers.mapGdeltArticle(
            GdeltArticleDto(
                url = "https://example.org/news",
                title = "Major city transit protest triggers civil unrest alert",
                seenDate = "20261215T090000Z",
                domain = "example.org",
                sourceCountry = "United States"
            )
        )!!
        assertEquals(HazardCategory.CONFLICT_UNREST, gdelt.category)

        val eonet = RemoteMappers.mapEonetEvent(
            EonetEventDto(
                id = "EONET_1",
                title = "Ridge Wildfire",
                categories = listOf(EonetCategoryDto(id = "wildfires", title = "Wildfires")),
                geometry = listOf(
                    EonetGeometryDto(
                        date = "2026-12-15T10:00:00Z",
                        type = "Point",
                        coordinates = listOf(-122.3, 37.9)
                    )
                )
            ),
            userLat = 37.7749,
            userLon = -122.4194,
            maxRadiusKm = 150
        )!!
        assertEquals(HazardCategory.WILDFIRE, eonet.category)
        assertTrue(eonet.threatValue > 0)
    }

    @Test
    fun `sun event helper computes exact countdown to next sunrise or sunset using sector offset`() {
        val conditions = LocalConditions(
            temperatureC = 16.0,
            apparentTemperatureC = 15.0,
            humidityPercent = 50,
            windSpeedKmh = 12.0,
            windGustsKmh = 20.0,
            windDirectionDeg = 180,
            precipitationMm = 0.0,
            cloudCoverPercent = 10,
            pressureHpa = 1015.0,
            visibilityMeters = 10000.0,
            weatherCode = 0,
            isDay = true,
            uvIndex = 3.0,
            usAqi = 25,
            euAqi = 20,
            pm25 = 5.0,
            pm10 = 10.0,
            ozone = 40.0,
            carbonMonoxide = 200.0,
            dust = 2.0,
            kpIndex = 2.0,
            utcOffsetSeconds = -28800, // UTC-8
            sunriseIso = "2026-12-15T07:15",
            sunsetIso = "2026-12-15T16:55",
            sunriseScheduleIsos = listOf("2026-12-15T07:15", "2026-12-16T07:16"),
            sunsetScheduleIsos = listOf("2026-12-15T16:55", "2026-12-16T16:56"),
            hourlyForecast = emptyList(),
            fetchedAtEpochMs = 1_000L
        )
        // 2026-12-15T14:25 local (UTC-8) == 2026-12-15T22:25:00Z
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val nowMs = sdf.parse("2026-12-15T22:25")!!.time
        val next = SunEventHelper.computeNextSunEvent(conditions, nowMs)
        assertNotNull(next)
        assertFalse(next!!.isSunriseNext)
        assertEquals("Sunset", next.label)
        assertEquals("16:55", next.localTimeFormatted)
        assertEquals("Sunset in 2h 30m", next.remainingFormatted)
    }

    @Test
    fun `slippy tile math round trips coordinates and builds bounded 100 mile plan`() {
        val lat = 37.7749
        val lon = -122.4194
        val (x, y) = SlippyTileMath.latLonToTileFractional(lat, lon, 12)
        val (backLat, backLon) = SlippyTileMath.tileFractionalToLatLon(x, y, 12)
        assertEquals(lat, backLat, 0.001)
        assertEquals(lon, backLon, 0.001)

        val plan = SlippyTileMath.buildDownloadPlanFor100Miles(lat, lon)
        assertTrue(plan.isNotEmpty())
        assertTrue(plan.size <= 180)
        assertTrue(plan.any { it.z == 7 })
        assertTrue(plan.any { it.z == 12 })

        val dms = SlippyTileMath.formatDms(lat, lon)
        assertTrue(dms.contains("N") && dms.contains("W"))
    }

    @Test
    fun `tracker correlation engine detects Apple FindMy beacon and flags movement tracking`() {
        val applePayload = byteArrayOf(0x12, 0x19, 0x20, 0x01, 0x02, 0x03)
        val match = TrackerCorrelationEngine.identifyTrackerAdvertisement(
            macAddress = "AA:BB:CC:DD:EE:FF",
            serviceUuids = emptyList(),
            appleManufacturerData = applePayload,
            deviceName = null
        )
        assertNotNull(match)
        assertTrue(match!!.separatedFromOwner)

        val tileUuid = UUID.fromString("0000FEED-0000-1000-8000-00805F9B34FB")
        val tileMatch = TrackerCorrelationEngine.identifyTrackerAdvertisement(
            macAddress = "11:22:33:44:55:66",
            serviceUuids = listOf(tileUuid),
            appleManufacturerData = null,
            deviceName = null
        )
        assertNotNull(tileMatch)

        val startPoint = LocationPoint(37.7749, -122.4194, "Start")
        val movedPoint = LocationPoint(37.7850, -122.4194, "Moved ~1.1 km North")

        val first = TrackerCorrelationEngine.mergeSighting(
            existing = null,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:FF",
            rssi = -62,
            location = startPoint,
            nowMs = 100_000L
        )
        assertFalse(first.isSuspectedTracking)

        val second = TrackerCorrelationEngine.mergeSighting(
            existing = first,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:FF",
            rssi = -59,
            location = movedPoint,
            nowMs = 100_000L + 4 * 60_000L
        )
        assertTrue(second.isSuspectedTracking)
        assertTrue(second.maxDistanceMovedKm > 0.5)

        val hazard = TrackerCorrelationEngine.toHazardEvent(second)
        assertEquals(HazardCategory.COUNTER_TRACKING, hazard.category)
        assertEquals(ThreatSeverity.CRITICAL, hazard.severity)
        assertTrue(hazard.threatValue >= 85)
    }

    @Test
    fun `agi si mappers and siren filter behave accurately`() {
        val forecast = RemoteMappers.mapManifoldMarket(
            ManifoldMarketDto(
                id = "mkt1",
                question = "Will AGI be achieved before 2030?",
                probability = 0.42,
                uniqueBettorCount = 180,
                outcomeType = "BINARY",
                url = "https://manifold.markets/example/agi-2030"
            )
        )
        assertNotNull(forecast)
        assertEquals(42.0, forecast!!.probabilityPercent, 0.01)

        val hfModel = RemoteMappers.mapHuggingFaceModel(
            HuggingFaceModelDto(
                id = "org/frontier-reasoner",
                likes = 420,
                trendingScore = 78.6,
                downloads = 50_000L
            )
        )
        assertNotNull(hfModel)
        val resolvedHfModel = hfModel!!
        assertEquals(79, resolvedHfModel.trendingScore)

        val report = RemoteMappers.buildAgiProgressReport(
            forecasts = listOf(forecast),
            trendingModels = listOf(resolvedHfModel),
            totalResearchSignals = 2500,
            papers = emptyList(),
            fetchedAtEpochMs = 1_000L
        )
        assertNotNull(report)
        assertTrue(report!!.horizonIndex in 5..100)

        val localSevere = HazardEvent(
            id = "h1",
            title = "Tornado Warning",
            headline = "Take cover",
            description = "Radar confirmed",
            instruction = null,
            category = HazardCategory.WEATHER_ALERT,
            severity = ThreatSeverity.CRITICAL,
            sourceName = "NOAA",
            sourceUrl = null,
            latitude = 0.0,
            longitude = 0.0,
            distanceKm = 5.0,
            bearingDegrees = 0.0,
            magnitudeOrMetric = null,
            threatValue = 88,
            issuedAtEpochMs = 1000L,
            expiresAtEpochMs = null
        )
        val distantSevere = localSevere.copy(id = "h2", distanceKm = 320.0)
        val lowAgi = localSevere.copy(id = "h3", category = HazardCategory.AGI_FRONTIER, threatValue = 60)

        assertTrue(ThreatAssessor.isImmediateSirenCandidate(localSevere, minThreatValue = 60, radiusKm = 150))
        assertFalse(ThreatAssessor.isImmediateSirenCandidate(distantSevere, minThreatValue = 60, radiusKm = 150))
        assertFalse(ThreatAssessor.isImmediateSirenCandidate(lowAgi, minThreatValue = 50, radiusKm = 150))

        assertTrue(FieldReferenceData.aemtMedications.size >= 10)
        assertTrue(FieldReferenceData.aemtProcedures.size >= 5)
        assertTrue(FieldReferenceData.knots.size >= 6)
        assertTrue(FieldReferenceData.survivalEntries.size >= 5)
        assertTrue(FieldReferenceData.fireHazmatEntries.size >= 4)
        assertTrue(FieldReferenceData.sarOpsEntries.size >= 3)
        assertEquals(
            setOf(
                ReferenceSection.MEDICAL_AEMT,
                ReferenceSection.FIRE_HAZMAT,
                ReferenceSection.SAR_KNOTS,
                ReferenceSection.SURVIVAL
            ),
            ReferenceSection.entries.toSet()
        )
    }

    @Test
    fun `tracker whitelist and blacklist rules override correlation immediately`() {
        val applePayload = byteArrayOf(0x12, 0x19, 0x20, 0x01, 0x02, 0x03)
        val match = TrackerCorrelationEngine.identifyTrackerAdvertisement(
            macAddress = "AA:BB:CC:DD:EE:01",
            serviceUuids = emptyList(),
            appleManufacturerData = applePayload,
            deviceName = null
        )!!
        val startPoint = LocationPoint(37.7749, -122.4194, "Start")
        val movedPoint = LocationPoint(37.7850, -122.4194, "Moved")

        val whitelistRule = listOf(
            TrackerRule(
                trackerId = match.signatureKey,
                macAddress = "AA:BB:CC:DD:EE:01",
                vendorLabel = match.vendorLabel,
                isBlacklisted = false,
                addedAtEpochMs = 50_000L
            )
        )

        val whitelistedFirst = TrackerCorrelationEngine.mergeSighting(
            existing = null,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:01",
            rssi = -60,
            location = startPoint,
            nowMs = 100_000L,
            rules = whitelistRule
        )
        val whitelistedMoved = TrackerCorrelationEngine.mergeSighting(
            existing = whitelistedFirst,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:01",
            rssi = -58,
            location = movedPoint,
            nowMs = 100_000L + 5 * 60_000L,
            rules = whitelistRule
        )
        assertEquals(TrackerTrustStatus.WHITELISTED, whitelistedMoved.trustStatus)
        assertFalse(whitelistedMoved.isSuspectedTracking)

        val blacklistRule = listOf(
            TrackerRule(
                trackerId = match.signatureKey,
                macAddress = "AA:BB:CC:DD:EE:01",
                vendorLabel = match.vendorLabel,
                isBlacklisted = true,
                addedAtEpochMs = 50_000L
            )
        )
        val blacklistedSingleHit = TrackerCorrelationEngine.mergeSighting(
            existing = null,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:01",
            rssi = -70,
            location = startPoint,
            nowMs = 200_000L,
            rules = blacklistRule
        )
        assertEquals(1, blacklistedSingleHit.sightingCount)
        assertEquals(TrackerTrustStatus.BLACKLISTED, blacklistedSingleHit.trustStatus)
        assertTrue(blacklistedSingleHit.isSuspectedTracking)

        // Flip existing neutral suspected tracker dynamically via applyTrustRuleToExisting
        val neutralFirst = TrackerCorrelationEngine.mergeSighting(
            existing = null,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:01",
            rssi = -62,
            location = startPoint,
            nowMs = 100_000L
        )
        val neutralSuspected = TrackerCorrelationEngine.mergeSighting(
            existing = neutralFirst,
            match = match,
            macAddress = "AA:BB:CC:DD:EE:01",
            rssi = -58,
            location = movedPoint,
            nowMs = 100_000L + 5 * 60_000L
        )
        assertTrue(neutralSuspected.isSuspectedTracking)

        val flippedWhite = TrackerCorrelationEngine.applyTrustRuleToExisting(neutralSuspected, whitelistRule)
        assertEquals(TrackerTrustStatus.WHITELISTED, flippedWhite.trustStatus)
        assertFalse(flippedWhite.isSuspectedTracking)

        val flippedBackNeutral = TrackerCorrelationEngine.applyTrustRuleToExisting(flippedWhite, emptyList())
        assertEquals(TrackerTrustStatus.NEUTRAL, flippedBackNeutral.trustStatus)
        assertTrue(flippedBackNeutral.isSuspectedTracking)
    }

    @Test
    fun `unit formatter switches cleanly between metric and imperial measurements`() {
        assertEquals("20°C", UnitFormatter.formatTemperature(20.0, useImperial = false))
        assertEquals("68°F", UnitFormatter.formatTemperature(20.0, useImperial = true))

        assertEquals("100 km/h", UnitFormatter.formatWindSpeed(100.0, useImperial = false))
        assertEquals("62 mph", UnitFormatter.formatWindSpeed(100.0, useImperial = true))
        assertEquals("20/40 km/h", UnitFormatter.formatWindSpeedAndGusts(20.0, 40.0, useImperial = false))
        assertEquals("12/25 mph", UnitFormatter.formatWindSpeedAndGusts(20.0, 40.0, useImperial = true))

        assertEquals("150 km", UnitFormatter.formatDistanceKm(150.0, useImperial = false))
        assertEquals("93 mi", UnitFormatter.formatDistanceKm(150.0, useImperial = true))
        assertEquals("10.0 km", UnitFormatter.formatDistanceKm(10.0, useImperial = false, decimals = 1))
        assertEquals("6.2 mi", UnitFormatter.formatDistanceKm(10.0, useImperial = true, decimals = 1))

        assertEquals("1000 m", UnitFormatter.formatElevation(1000.0, useImperial = false))
        assertEquals("3281 ft", UnitFormatter.formatElevation(1000.0, useImperial = true))

        assertEquals("1013 hPa", UnitFormatter.formatPressure(1013.25, useImperial = false))
        assertEquals("29.92 inHg", UnitFormatter.formatPressure(1013.25, useImperial = true))

        assertEquals("25.4 mm", UnitFormatter.formatPrecipitation(25.4, useImperial = false))
        assertEquals("1.00 in", UnitFormatter.formatPrecipitation(25.4, useImperial = true))

        assertEquals("5.0 km", UnitFormatter.formatVisibility(5000.0, useImperial = false))
        assertEquals("3.1 mi", UnitFormatter.formatVisibility(5000.0, useImperial = true))
        assertEquals("500 m", UnitFormatter.formatVisibility(500.0, useImperial = false))
        assertEquals("0.3 mi", UnitFormatter.formatVisibility(500.0, useImperial = true))
        assertEquals("328 ft", UnitFormatter.formatVisibility(100.0, useImperial = true))

        assertEquals(70.0, UnitFormatter.lbsToKg(154.32358), 0.1)
        assertEquals(154.3, UnitFormatter.kgToLbs(70.0), 0.1)
    }

    @Test
    fun `risk calibration keeps calm rural scenario at advisory instead of false high alert`() {
        // 1. Resolved Statuspage incident must be ADVISORY, not HIGH
        val resolvedGithub = RemoteMappers.mapStatuspageIncident(
            providerName = "GitHub",
            dto = StatuspageIncidentDto(
                id = "gh-1",
                name = "Increased latency for GitHub notifications",
                status = "resolved",
                impact = "major",
                updatedAt = "2026-12-15T12:00:00Z"
            ),
            nowMs = 1_797_338_000_000L
        )
        assertNotNull(resolvedGithub)
        assertEquals(ThreatSeverity.ADVISORY, resolvedGithub!!.severity)

        // 2. NASA EONET respects user radius and classifies prescribed burns as ADVISORY
        val nearbyRxBurn = RemoteMappers.mapEonetEvent(
            event = EonetEventDto(
                id = "EONET_RX_1",
                title = "Prescribed Fire RX Unit 7, Example County",
                categories = listOf(EonetCategoryDto(id = "wildfires", title = "Wildfires")),
                geometry = listOf(
                    EonetGeometryDto(
                        date = "2026-12-15T10:00:00Z",
                        type = "Point",
                        coordinates = listOf(-84.95, 47.05) // ~68 km SE of the user
                    )
                )
            ),
            userLat = 47.5949,
            userLon = -85.3383,
            maxRadiusKm = 150
        )
        assertNotNull(nearbyRxBurn)
        assertEquals(ThreatSeverity.ADVISORY, nearbyRxBurn!!.severity)
        assertTrue(nearbyRxBurn.headline.startsWith("Prescribed Burn"))

        val outOfRangeBurn = RemoteMappers.mapEonetEvent(
            event = EonetEventDto(
                id = "EONET_FAR_1",
                title = "Distant Prescribed Burn",
                categories = listOf(EonetCategoryDto(id = "wildfires", title = "Wildfires")),
                geometry = listOf(
                    EonetGeometryDto(
                        date = "2026-12-15T10:00:00Z",
                        type = "Point",
                        coordinates = listOf(-88.2, 47.6) // ~215 km W of the user
                    )
                )
            ),
            userLat = 47.5949,
            userLon = -85.3383,
            maxRadiusKm = 150
        )
        assertEquals(null, outOfRangeBurn)

        // 3. Distant M3.8 quake at ~96 km is ADVISORY, not MODERATE
        val distantQuake = RemoteMappers.mapUsgsEarthquake(
            feature = UsgsFeatureDto(
                id = "mb123",
                properties = UsgsPropertiesDto(
                    mag = 3.8,
                    place = "2 km SE of Example Lake",
                    time = 1_797_330_000_000L,
                    tsunami = 0,
                    title = "M 3.8 - 2 km SE of Example Lake"
                ),
                geometry = UsgsGeometryDto(coordinates = listOf(-84.22, 48.01, 10.0))
            ),
            userLat = 47.5949,
            userLon = -85.3383
        )
        assertNotNull(distantQuake)
        assertEquals(ThreatSeverity.ADVISORY, distantQuake!!.severity)

        // 4. Global CISA CVEs + resolved outage + local advisory signals do NOT produce HIGH 94/100
        val cve = RemoteMappers.mapCisaVulnerability(
            CisaVulnerabilityDto(
                cveId = "CVE-2026-9999",
                vendorProject = "Vendor",
                product = "Server",
                vulnerabilityName = "Auth Bypass",
                dateAdded = "2026-12-15",
                knownRansomwareCampaignUse = "Known"
            )
        )!!
        val (overallSev, overallScore) = ThreatAssessor.assessOverall(
            listOf(resolvedGithub, nearbyRxBurn, distantQuake, cve)
        )
        assertEquals(ThreatSeverity.ADVISORY, overallSev)
        assertTrue("Expected calibrated advisory score <= 42, got $overallScore", overallScore <= 42)
        assertFalse(ThreatAssessor.isImmediateSirenCandidate(cve, minThreatValue = 40, radiusKm = 150))
        assertFalse(ThreatAssessor.isImmediateSirenCandidate(nearbyRxBurn, minThreatValue = 20, radiusKm = 150))

        // 5. NOAA SWPC JSON object schema parses Kp cleanly
        val kpObjJson = """[{"time_tag":"2026-12-15T15:00:00","Kp":1.67},{"time_tag":"2026-12-15T18:00:00","Kp":2.00}]"""
        val kpArrJson = """[["time_tag","Kp"],["2026-12-15 18:00:00","4.33"]]"""
        assertEquals(2.0, RemoteMappers.extractLatestKpIndexFromJson(kpObjJson)!!, 0.01)
        assertEquals(4.33, RemoteMappers.extractLatestKpIndexFromJson(kpArrJson)!!, 0.01)
    }

    @Test
    fun `privacy sanitizer enforces read-only methods, blocks Google hosts, and masks outbound coordinates`() {
        // 1. Read-only GET/HEAD allowed; mutating methods throw IOException
        PrivacyRequestSanitizer.validateReadOnlyMethod("GET")
        PrivacyRequestSanitizer.validateReadOnlyMethod("HEAD")
        listOf("POST", "PUT", "PATCH", "DELETE").forEach { method ->
            try {
                PrivacyRequestSanitizer.validateReadOnlyMethod(method)
                fail("Expected $method to be blocked")
            } catch (_: IOException) {
                // expected
            }
        }

        // 2. Open-source hosts allowed; Google / Firebase / Analytics hosts blocked
        listOf(
            "api.open-meteo.com",
            "api.weather.gov",
            "earthquake.usgs.gov",
            "eonet.gsfc.nasa.gov",
            "tile.opentopomap.org"
        ).forEach { host ->
            PrivacyRequestSanitizer.validateRequestHost(host)
        }
        listOf(
            "www.google.com",
            "location.googleapis.com",
            "www.google-analytics.com",
            "firestore.googleapis.com",
            "app-measurement.com",
            "myproject.firebaseio.com",
            "reports.crashlytics.com"
        ).forEach { blockedHost ->
            try {
                PrivacyRequestSanitizer.validateRequestHost(blockedHost)
                fail("Expected $blockedHost to be blocked")
            } catch (_: IOException) {
                // expected
            }
        }

        // 3. Coordinate masking snaps to 0.02° (~2.2 km) local and 0.1° (~11 km) regional grids
        assertEquals(47.60, PrivacyRequestSanitizer.maskCoordinateForLocalWeather(47.5949), 0.0001)
        assertEquals(-85.34, PrivacyRequestSanitizer.maskCoordinateForLocalWeather(-85.3383), 0.0001)
        assertEquals(47.6, PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(47.5949), 0.0001)
        assertEquals(-85.3, PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(-85.3383), 0.0001)

        // 4. Local GPS labeling needs zero external reverse geocoder
        assertEquals(
            "GPS 47.59°N, 85.34°W",
            PrivacyRequestSanitizer.formatLocalGpsLabel(47.5949, -85.3383)
        )

        // 5. GDELT conflict query hides live GPS coordinates but preserves regional context for manual sectors
        val gpsLoc = LocationPoint(
            latitude = 47.5949,
            longitude = -85.3383,
            displayName = "GPS 47.59°N, 85.34°W",
            adminArea = "On-Device GNSS",
            isDeviceGps = true
        )
        val gpsQuery = PrivacyRequestSanitizer.buildConflictQuery(gpsLoc)
        assertFalse(gpsQuery.contains("47.59"))
        assertFalse(gpsQuery.contains("GPS"))

        val manualLoc = LocationPoint(
            latitude = 47.5949,
            longitude = -85.3383,
            displayName = "Example Ridge",
            adminArea = "Example Region, US",
            countryCode = "US",
            isDeviceGps = false
        )
        val manualQuery = PrivacyRequestSanitizer.buildConflictQuery(manualLoc)
        assertTrue(manualQuery.contains("\"Example Region\""))
        assertFalse(manualQuery.contains("47.59"))
    }

    @Test
    fun `garmin fenix 8 watch bridge serves compact read-only loopback json and blocks POST`() {
        val snapshot = com.example.domain.model.SituationalSnapshot(
            location = LocationPoint(47.5949, -85.3383, "Example Ridge", "Example Region", "US"),
            radiusKm = 150,
            conditions = LocalConditions(
                temperatureC = 2.0,
                apparentTemperatureC = 0.0,
                humidityPercent = 68,
                windSpeedKmh = 10.0,
                windGustsKmh = 18.0,
                windDirectionDeg = 270,
                precipitationMm = 0.0,
                cloudCoverPercent = 50,
                pressureHpa = 1018.0,
                visibilityMeters = 10_000.0,
                weatherCode = 2,
                isDay = true,
                uvIndex = 1.5,
                usAqi = 18,
                euAqi = 15,
                pm25 = 4.2,
                pm10 = 7.5,
                ozone = 42.0,
                carbonMonoxide = 180.0,
                dust = 1.0,
                kpIndex = 2.0,
                hourlyForecast = emptyList(),
                fetchedAtEpochMs = 1_797_349_200_000L
            ),
            hazards = emptyList(),
            overallThreatLevel = ThreatSeverity.ADVISORY,
            threatScore = 37,
            feedStatuses = emptyList(),
            isFromOfflineCache = false,
            lastSyncedEpochMs = 1_797_349_200_000L
        )

        val json = GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot = snapshot,
            useImperial = true,
            suspectedTrackerCount = 0,
            nowMs = 1_797_349_200_000L
        )
        assertTrue("Payload must stay compact for Connect IQ background RAM", json.length < 512)
        assertTrue(json.contains("\"sec\":\"Example Ridge\""))
        assertTrue(json.contains("\"score\":37"))
        assertTrue(json.contains("\"lvl\":\"ADVISORY\""))
        assertTrue(json.contains("°F"))
        assertTrue(json.contains("inHg"))

        // Spin up local loopback bridge on an ephemeral high port and test GET vs POST
        val port = 18765
        val bridge = GarminWatchBridgeServer()
        bridge.updatePayload(snapshot, useImperial = true, suspectedTrackerCount = 0)
        bridge.start(port)
        try {
            assertTrue(bridge.state.value.isRunning)

            val getConn = java.net.URL("http://127.0.0.1:$port/vigil.json")
                .openConnection() as java.net.HttpURLConnection
            getConn.requestMethod = "GET"
            assertEquals(200, getConn.responseCode)
            val body = getConn.inputStream.bufferedReader().readText()
            assertTrue(body.contains("\"sec\":\"Example Ridge\""))
            getConn.disconnect()

            val postConn = java.net.URL("http://127.0.0.1:$port/vigil.json")
                .openConnection() as java.net.HttpURLConnection
            postConn.requestMethod = "POST"
            postConn.doOutput = true
            postConn.outputStream.use { it.write("{}".toByteArray()) }
            assertEquals(405, postConn.responseCode)
            postConn.disconnect()
        } finally {
            bridge.stop()
        }
        assertFalse(bridge.state.value.isRunning)
    }
}


