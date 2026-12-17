package com.example

import com.example.data.lightning.BlitzortungDecoder
import com.example.data.lightning.LightningMonitor
import com.example.data.lightning.LightningTracker
import com.example.data.mapper.RemoteMappers
import com.example.data.remote.api.OverpassApi
import com.example.data.remote.dto.FaaTfrFeatureDto
import com.example.data.remote.dto.FaaTfrGeometryDto
import com.example.data.remote.dto.FaaTfrPropertiesDto
import com.example.data.remote.dto.FaaTfrResponse
import com.example.data.remote.dto.NwsAlertPropertiesDto
import com.example.data.remote.dto.NwsAlertsResponse
import com.example.data.remote.dto.NwsFeatureDto
import com.example.data.remote.dto.NwsGeoJsonGeometryDto
import com.example.data.remote.dto.NwsObservationPropertiesDto
import com.example.data.remote.dto.NwsObservationResponse
import com.example.data.remote.dto.NwsObservationStationsResponse
import com.example.data.remote.dto.NwsPointResponse
import com.example.data.remote.dto.NwsUnitValueDto
import com.example.data.remote.dto.OverpassCenterDto
import com.example.data.remote.dto.OverpassElementDto
import com.example.data.remote.dto.OverpassResponse
import com.example.data.repository.FacilityCacheDto
import com.example.data.repository.FacilityRepository
import com.example.data.watch.GarminWatchBridgeServer
import com.example.data.watch.GarminWatchPayloadBuilder
import com.example.domain.model.DailyConditionPoint as DomainDailyPoint
import com.example.domain.model.DailyConditionPoint
import com.example.domain.model.FacilityType
import com.example.domain.model.HazardCategory
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatSeverity
import com.example.domain.model.UserPreferences
import com.example.domain.util.GeoMath
import com.example.domain.util.PrivacyRequestSanitizer
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class DataSourceExpansionTest {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    private fun fixtureText(name: String): String =
        javaClass.getResourceAsStream("/$name")
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: error("missing test fixture $name")

    private inline fun <reified T> parseFixture(name: String): T =
        moshi.adapter(T::class.java).fromJson(fixtureText(name))
            ?: error("fixture $name did not parse")

    private fun carryOverConditions() = LocalConditions(
        temperatureC = 5.0,
        apparentTemperatureC = 4.0,
        humidityPercent = 70,
        windSpeedKmh = 12.0,
        windGustsKmh = 20.0,
        windDirectionDeg = 180,
        precipitationMm = 0.0,
        cloudCoverPercent = 40,
        pressureHpa = 1010.0,
        visibilityMeters = 9000.0,
        weatherCode = 2,
        isDay = false,
        uvIndex = null,
        elevationMeters = 1609.0,
        utcOffsetSeconds = -25200,
        sunriseIso = "2026-12-17T07:18",
        sunsetIso = "2026-12-17T16:44",
        sunriseScheduleIsos = listOf("2026-12-17T07:18", "2026-12-18T07:19"),
        sunsetScheduleIsos = listOf("2026-12-17T16:44", "2026-12-18T16:45"),
        usAqi = null,
        euAqi = null,
        pm25 = null,
        pm10 = null,
        ozone = null,
        carbonMonoxide = null,
        dust = null,
        hourlyForecast = emptyList(),
        dailyForecast = listOf(
            DailyConditionPoint(
                dateIso = "2026-12-17",
                dayLabel = "Today",
                weatherCode = 2,
                tempMaxC = 3.0,
                tempMinC = -4.0,
                precipProbMax = 10,
                uvMax = null,
                sunriseIso = "2026-12-17T07:18",
                sunsetIso = "2026-12-17T16:44"
            )
        ),
        fetchedAtEpochMs = 1_000L
    )

    private fun testSnapshot(location: LocationPoint) = SituationalSnapshot(
        location = location,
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
        threatScore = 20,
        feedStatuses = emptyList(),
        isFromOfflineCache = false,
        lastSyncedEpochMs = 1_797_349_200_000L
    )

    // ---------- 1. Auto-sync default ----------

    @Test
    fun `default preferences auto-sync every 15 minutes`() {
        assertEquals(15, UserPreferences().syncIntervalMinutes)
        assertTrue(UserPreferences().lightningEnabled)
    }

    // ---------- 2. Fixture DTO parsing via real Moshi adapters ----------

    @Test
    fun `nws point stations observation and national fixtures parse through moshi`() {
        val point = parseFixture<NwsPointResponse>("nws_point.json")
        assertEquals(
            "https://api.weather.gov/gridpoints/BOU/63,62/stations",
            point.properties?.observationStations
        )

        val stations = parseFixture<NwsObservationStationsResponse>("nws_stations.json")
        assertEquals(
            listOf("KBJC", "KBKF", "KAPA"),
            stations.features.orEmpty().map { it.properties?.stationIdentifier }
        )

        val obs = parseFixture<NwsObservationResponse>("nws_observation_latest.json")
        val props = obs.properties!!
        assertEquals("2026-12-17T01:58:00+00:00", props.timestamp)
        assertEquals(-2.8, props.temperature?.value!!, 0.001)
        assertEquals("wmoUnit:km_h-1", props.windSpeed?.unitCode)
        assertEquals(102310.0, props.seaLevelPressure?.value!!, 0.001)
        assertTrue(props.icon.orEmpty().contains("/night/"))

        val national = parseFixture<NwsAlertsResponse>("nws_national_immediate.json")
        val features = national.features.orEmpty()
        assertEquals(3, features.size)
        assertTrue(features.all { it.geometry == null })
        assertTrue(features.all { it.properties?.event == "Storm Warning" })
    }

    @Test
    fun `faa tfr and overpass fixtures parse through moshi`() {
        val tfr = parseFixture<FaaTfrResponse>("faa_tfr_wfs.json")
        val features = tfr.features.orEmpty()
        assertEquals(54, features.size)
        assertEquals(
            setOf("SECURITY", "VIP", "SPACE OPERATIONS", "HAZARDS"),
            features.map { it.properties?.legal }.toSet()
        )
        assertEquals("5/6914-1-FDC-F", features.first().properties?.notamKey)
        assertEquals("Polygon", features.first().geometry?.type)

        val overpass = parseFixture<OverpassResponse>("overpass_hospital_police.json")
        val elements = overpass.elements.orEmpty()
        assertEquals(179, elements.size)
        assertEquals(
            setOf("node", "way", "relation"),
            elements.map { it.type }.toSet()
        )
        assertTrue(elements.any { it.center != null })
    }

    // ---------- 3. mapNwsObservation ----------

    @Test
    fun `nws observation maps units night icon and carry-over fields`() {
        val props = parseFixture<NwsObservationResponse>("nws_observation_latest.json")
            .properties!!
        val observedMs = Instant.parse("2026-12-17T01:58:00+00:00").toEpochMilli()
        val nowMs = observedMs + 30 * 60_000L

        val mapped = RemoteMappers.mapNwsObservation(
            props, airQuality = null, kpIndex = 2.5,
            carryOver = carryOverConditions(), nowMs = nowMs
        )!!

        assertEquals(-2.8, mapped.temperatureC, 0.001)
        assertEquals(props.windChill?.value!!, mapped.apparentTemperatureC, 0.001)
        assertEquals(52, mapped.humidityPercent)
        assertEquals(18.36, mapped.windSpeedKmh, 0.001)
        // windGust is null in the fixture -> falls back to wind speed
        assertEquals(18.36, mapped.windGustsKmh, 0.001)
        assertEquals(140, mapped.windDirectionDeg)
        // seaLevelPressure 102310 Pa -> 1023.10 hPa
        assertEquals(1023.10, mapped.pressureHpa, 0.01)
        assertEquals(16090.0, mapped.visibilityMeters!!, 0.001)
        assertEquals(2, mapped.weatherCode) // "Mostly Clear" -> mostly
        assertFalse(mapped.isDay) // icon contains /night/
        assertEquals(2.5, mapped.kpIndex!!, 0.001)
        assertEquals(observedMs, mapped.fetchedAtEpochMs)
        assertTrue(mapped.hourlyForecast.isEmpty())

        // Carry-over keeps sun schedule, timezone and elevation working
        assertEquals(1609.0, mapped.elevationMeters!!, 0.001)
        assertEquals(-25200, mapped.utcOffsetSeconds)
        assertEquals("2026-12-17T07:18", mapped.sunriseIso)
        assertEquals("2026-12-17T16:44", mapped.sunsetIso)
        assertEquals(2, mapped.sunriseScheduleIsos.size)
        assertEquals(2, mapped.sunsetScheduleIsos.size)
        assertEquals(1, mapped.dailyForecast.size)
    }

    @Test
    fun `nws observation rejects missing temperature and stale observations`() {
        val props = parseFixture<NwsObservationResponse>("nws_observation_latest.json")
            .properties!!
        val observedMs = Instant.parse("2026-12-17T01:58:00+00:00").toEpochMilli()

        val noTemp = props.copy(
            temperature = NwsUnitValueDto(unitCode = "wmoUnit:degC", value = null)
        )
        assertNull(
            RemoteMappers.mapNwsObservation(noTemp, null, null, null, observedMs + 60_000)
        )
        assertNull(
            RemoteMappers.mapNwsObservation(props, null, null, null, observedMs + 2 * 3_600_000L + 1)
        )
        // Exactly at the 2 h boundary is still rejected (>= 2 h old)
        assertNull(
            RemoteMappers.mapNwsObservation(props, null, null, null, observedMs + 2 * 3_600_000L)
        )
    }

    // ---------- 4. NWS alert ranking ----------

    private fun nwsFeature(
        event: String = "Severe Thunderstorm Warning",
        severity: String = "Severe",
        urgency: String = "Expected",
        certainty: String = "Likely"
    ) = NwsFeatureDto(
        id = "urn:test",
        properties = NwsAlertPropertiesDto(
            id = "https://api.weather.gov/alerts/urn:test",
            event = event,
            severity = severity,
            urgency = urgency,
            certainty = certainty
        )
    )

    @Test
    fun `nws urgency and certainty adjust threat value with ordering and clamps`() {
        val immediate = RemoteMappers.mapNwsAlert(
            nwsFeature(urgency = "Immediate", certainty = "Observed"), 40.0, -105.0
        )!!
        val expected = RemoteMappers.mapNwsAlert(
            nwsFeature(urgency = "Expected", certainty = "Likely"), 40.0, -105.0
        )!!
        val future = RemoteMappers.mapNwsAlert(
            nwsFeature(urgency = "Future", certainty = "Possible"), 40.0, -105.0
        )!!

        assertEquals(ThreatSeverity.HIGH, immediate.severity)
        assertTrue(immediate.threatValue > expected.threatValue)
        assertTrue(expected.threatValue > future.threatValue)
        assertEquals(85, immediate.threatValue)
        assertEquals(73, expected.threatValue)
        assertEquals(61, future.threatValue)

        // Clamp at the bottom: advisory base minus Past/Unlikely cannot go below 5
        val floor = RemoteMappers.mapNwsAlert(
            nwsFeature(
                severity = "Minor",
                urgency = "Past",
                certainty = "Unlikely"
            ), 40.0, -105.0
        )!!
        assertEquals(5, floor.threatValue)
        assertEquals(ThreatSeverity.ADVISORY, floor.severity)

        // Clamp at the top: extreme radiological immediate stays at 100
        val ceiling = RemoteMappers.mapNwsAlert(
            nwsFeature(
                event = "Radiological Hazard Warning",
                severity = "Extreme",
                urgency = "Immediate",
                certainty = "Observed"
            ), 40.0, -105.0
        )!!
        assertEquals(100, ceiling.threatValue)
        assertEquals(ThreatSeverity.CRITICAL, ceiling.severity)
        assertEquals(HazardCategory.CBRN_HAZMAT, ceiling.category)
    }

    // ---------- 5. polygonCentroidAndRadiusKm ----------

    @Test
    fun `polygon centroid and radius handle polygon multipolygon and garbage`() {
        val square = listOf(
            listOf(
                listOf(-105.0, 40.0), listOf(-104.0, 40.0),
                listOf(-104.0, 41.0), listOf(-105.0, 41.0),
                listOf(-105.0, 40.0)
            )
        )
        val (clat, clon, radius) = GeoMath.polygonCentroidAndRadiusKm(square)!!
        assertEquals(40.4, clat, 0.01)
        assertEquals(-104.6, clon, 0.01)
        assertTrue(radius in 40.0..120.0)

        val multi = listOf(square, square)
        val (mlat, mlon, mradius) = GeoMath.polygonCentroidAndRadiusKm(multi)!!
        assertEquals(clat, mlat, 0.001)
        assertEquals(clon, mlon, 0.001)
        assertEquals(radius, mradius, 0.001)

        assertNull(GeoMath.polygonCentroidAndRadiusKm(null))
        assertNull(GeoMath.polygonCentroidAndRadiusKm("not geojson"))
        assertNull(GeoMath.polygonCentroidAndRadiusKm(mapOf("type" to "Polygon")))
    }

    // ---------- 6. mapNwsRegionalAlert ----------

    private fun polygonAround(lat: Double, lon: Double, halfDeg: Double = 0.1) =
        listOf(
            listOf(
                listOf(lon - halfDeg, lat - halfDeg), listOf(lon + halfDeg, lat - halfDeg),
                listOf(lon + halfDeg, lat + halfDeg), listOf(lon - halfDeg, lat + halfDeg),
                listOf(lon - halfDeg, lat - halfDeg)
            )
        )

    @Test
    fun `regional alert keeps nearby polygons drops far and filters no-geometry`() {
        val userLat = 40.0
        val userLon = -105.0

        // Polygon ~28 km away: edge distance is positive but within radius
        val nearFeature = NwsFeatureDto(
            id = "near",
            properties = NwsAlertPropertiesDto(
                id = "https://api.weather.gov/alerts/urn:near",
                event = "Winter Storm Warning",
                severity = "Severe",
                urgency = "Immediate",
                certainty = "Observed"
            ),
            geometry = NwsGeoJsonGeometryDto(
                type = "Polygon",
                coordinates = polygonAround(40.2, -104.8)
            )
        )
        val kept = RemoteMappers.mapNwsRegionalAlert(nearFeature, userLat, userLon, 150)!!
        val edgeKm = kept.distanceKm!!
        assertTrue(edgeKm > 0.0)
        assertTrue(edgeKm < 40.0)
        assertNotNull(kept.latitude)
        assertNotNull(kept.longitude)
        assertEquals(ThreatSeverity.HIGH, kept.severity)
        assertTrue(kept.id.startsWith("nws_"))

        // Same polygon viewed from ~1200 km away is dropped
        assertNull(
            RemoteMappers.mapNwsRegionalAlert(nearFeature, 30.0, -100.0, 150)
        )

        // No geometry + ordinary event -> dropped
        val stormNoGeom = nwsFeature(event = "Storm Warning")
        assertNull(
            RemoteMappers.mapNwsRegionalAlert(stormNoGeom, userLat, userLon, 150)
        )

        // No geometry + national-scope keyword -> kept with null distance/location
        val missileNoGeom = nwsFeature(event = "Missile Warning")
        val national = RemoteMappers.mapNwsRegionalAlert(
            missileNoGeom, userLat, userLon, 150
        )!!
        assertNull(national.distanceKm)
        assertNull(national.latitude)
        assertNull(national.longitude)
        assertTrue(national.id.startsWith("nws_"))
    }

    // ---------- 7. mapFaaTfr + NOTAM dedup ----------

    private fun tfrFeature(
        notamKey: String,
        lat: Double,
        lon: Double,
        halfDeg: Double = 0.05,
        legal: String = "SECURITY",
        gid: Long = 1L
    ) = FaaTfrFeatureDto(
        properties = FaaTfrPropertiesDto(
            notamKey = notamKey,
            title = "Test Restricted Area",
            state = "TX",
            legal = legal,
            cnsLocationId = "ZHU",
            gid = gid
        ),
        geometry = FaaTfrGeometryDto(
            type = "Polygon",
            coordinates = polygonAround(lat, lon, halfDeg)
        )
    )

    @Test
    fun `faa tfr maps inside moderate outside advisory and dedupes per notam`() {
        // User inside the restricted polygon -> MODERATE, edge distance 0
        val inside = RemoteMappers.mapFaaTfr(
            tfrFeature("6/1234-1-FDC-F", 30.0, -95.0),
            userLat = 30.0, userLon = -95.0, radiusKm = 150
        )!!
        assertEquals(HazardCategory.AIRSPACE, inside.category)
        assertEquals(ThreatSeverity.MODERATE, inside.severity)
        assertEquals(0.0, inside.distanceKm!!, 0.001)
        assertEquals("tfr_6/1234", inside.id)
        assertEquals("FAA TFR: Security", inside.title)
        assertTrue(inside.headline.contains("inside area"))
        assertTrue(inside.instruction.orEmpty().contains("tfr.faa.gov"))
        assertEquals("FAA TFR", inside.sourceName)

        // Same polygon, user ~85 km east -> ADVISORY with edge distance
        val outside = RemoteMappers.mapFaaTfr(
            tfrFeature("6/1234-1-FDC-F", 30.0, -95.0),
            userLat = 30.0, userLon = -94.0, radiusKm = 150
        )!!
        assertEquals(ThreatSeverity.ADVISORY, outside.severity)
        assertTrue(outside.distanceKm!! > 0.0)

        // Beyond the requested radius -> dropped
        assertNull(
            RemoteMappers.mapFaaTfr(
                tfrFeature("6/1234-1-FDC-F", 30.0, -95.0),
                userLat = 30.0, userLon = -94.0, radiusKm = 50
            )
        )

        // Two features sharing one NOTAM id collapse to the nearest
        val near = RemoteMappers.mapFaaTfr(
            tfrFeature("7/999-2-FDC-F", 30.0, -95.0, gid = 11),
            userLat = 30.0, userLon = -95.0, radiusKm = 1000
        )!!
        val far = RemoteMappers.mapFaaTfr(
            tfrFeature("7/999-9-FDC-F", 35.0, -90.0, gid = 12),
            userLat = 30.0, userLon = -95.0, radiusKm = 1000
        )!!
        assertEquals(near.id, far.id)
        val collapsed = RemoteMappers.collapseToNearestPerId(listOf(far, near))
        assertEquals(1, collapsed.size)
        assertEquals(0.0, collapsed.first().distanceKm!!, 0.001)
    }

    // ---------- 8. Facilities ----------

    private class FakeOverpass(private val response: OverpassResponse) : OverpassApi {
        var lastQuery: String? = null
        override suspend fun query(data: String): OverpassResponse {
            lastQuery = data
            return response
        }
    }

    private fun tempCacheFile(): File =
        File.createTempFile("facilities", ".json").apply { deleteOnExit() }

    private fun facilityCacheJson(
        centerLat: Double,
        centerLon: Double,
        fetchedAtEpochMs: Long,
        items: List<FacilityCacheDto.FacilityItem>
    ): String = moshi.adapter(FacilityCacheDto::class.java).toJson(
        FacilityCacheDto(
            centerLat = centerLat,
            centerLon = centerLon,
            fetchedAtEpochMs = fetchedAtEpochMs,
            facilities = items
        )
    )

    @Test
    fun `overpass fixture parse keeps node way relation and drops emergency-no hospitals`() {
        val repo = FacilityRepository(
            cacheFile = tempCacheFile(),
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )
        val response = parseFixture<OverpassResponse>("overpass_hospital_police.json")
        val parsed = repo.parseElements(response)

        // 179 elements - 16 hospitals tagged emergency=no
        assertEquals(163, parsed.size)
        val ids = parsed.map { it.id }.toSet()
        assertTrue(358949545L in ids) // hospital node, emergency=yes -> kept
        assertTrue(366395618L in ids) // police node
        assertTrue(39991090L in ids) // hospital way via center
        assertTrue(8095094L in ids) // hospital relation via center

        // Every element tagged emergency=no must be absent from the cache items
        val emergencyNoIds = response.elements.orEmpty()
            .filter { it.tags?.get("emergency") == "no" }
            .map { it.id }
            .toSet()
        assertTrue(emergencyNoIds.isNotEmpty())
        assertTrue(parsed.none { it.id in emergencyNoIds })
    }

    @Test
    fun `overpass synthetic elements resolve positions names and fallbacks`() {
        val repo = FacilityRepository(
            cacheFile = tempCacheFile(),
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )
        val response = OverpassResponse(
            elements = listOf(
                OverpassElementDto(
                    type = "node", id = 1, lat = 40.01, lon = -105.01,
                    tags = mapOf("amenity" to "hospital", "name" to "General Hospital")
                ),
                OverpassElementDto(
                    type = "way", id = 2,
                    center = OverpassCenterDto(lat = 40.02, lon = -105.02),
                    tags = mapOf("amenity" to "police")
                ),
                OverpassElementDto(
                    type = "relation", id = 3,
                    center = OverpassCenterDto(lat = 40.03, lon = -105.03),
                    tags = mapOf("amenity" to "police", "operator" to "County SO")
                ),
                OverpassElementDto(
                    type = "node", id = 4, lat = 40.04, lon = -105.04,
                    tags = mapOf("amenity" to "hospital", "emergency" to "no")
                )
            )
        )
        val parsed = repo.parseElements(response)
        assertEquals(3, parsed.size)

        val hospital = parsed.first { it.id == 1L }
        assertEquals("HOSPITAL", hospital.type)
        assertEquals("General Hospital", hospital.name)
        assertEquals(40.01, hospital.latitude, 0.0001)

        val wayPolice = parsed.first { it.id == 2L }
        assertEquals("POLICE", wayPolice.type)
        assertEquals("Police", wayPolice.name) // fallback when no name/operator
        assertEquals(40.02, wayPolice.latitude, 0.0001)

        val relPolice = parsed.first { it.id == 3L }
        assertEquals("POLICE", relPolice.type)
        assertEquals("County SO", relPolice.name) // operator fallback
        assertEquals(40.03, relPolice.latitude, 0.0001)

        assertTrue(parsed.none { it.id == 4L }) // emergency=no hospital dropped
    }

    @Test
    fun `facility nearest caps at three hospitals and two police sorted by distance`() {
        val now = 1_800_000_000_000L
        val items = (1..5).map { i ->
            FacilityCacheDto.FacilityItem(
                id = 100L + i,
                type = "HOSPITAL",
                name = "Hospital $i",
                latitude = 40.0 + i * 0.01,
                longitude = -105.0
            )
        } + (1..4).map { i ->
            FacilityCacheDto.FacilityItem(
                id = 200L + i,
                type = "POLICE",
                name = "Police $i",
                latitude = 40.0 + i * 0.005,
                longitude = -105.0
            )
        }
        val file = tempCacheFile()
        file.writeText(facilityCacheJson(40.0, -105.0, now, items))
        val repo = FacilityRepository(
            cacheFile = file,
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )

        val nearest = runBlocking { repo.nearest(40.0, -105.0) }
        assertEquals(5, nearest.size)
        assertEquals(3, nearest.count { it.type == FacilityType.HOSPITAL })
        assertEquals(2, nearest.count { it.type == FacilityType.POLICE })
        // Sorted by distance; closest police (0.005 deg) must come first
        assertEquals("Police 1", nearest.first().name)
        assertTrue(nearest.zipWithNext().all { (a, b) -> a.distanceKm <= b.distanceKm })
        // The two farthest hospitals (0.04, 0.05 deg) are cut by the 3-hospital cap
        assertTrue(nearest.none { it.name == "Hospital 4" || it.name == "Hospital 5" })
    }

    @Test
    fun `facility staleness checks cache age and distance drift`() {
        val now = 1_800_000_000_000L
        val file = tempCacheFile()
        file.writeText(
            facilityCacheJson(
                40.0, -105.0, now - 60_000L,
                listOf(
                    FacilityCacheDto.FacilityItem(1, "HOSPITAL", "H", 40.01, -105.0)
                )
            )
        )
        val repo = FacilityRepository(
            cacheFile = file,
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )

        runBlocking {
            // Fresh cache near the query point -> not stale
            assertFalse(repo.isStale(40.001, -105.001, now))
            // Older than 24 h -> stale
            assertTrue(repo.isStale(40.0, -105.0, now + 25L * 3_600_000L))
            // Precise position > 10 km from cached centre -> stale
            assertTrue(repo.isStale(40.2, -105.0, now))
        }

        // No cache file at all -> stale
        val emptyRepo = FacilityRepository(
            cacheFile = tempCacheFile(),
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )
        runBlocking { assertTrue(emptyRepo.isStale(40.0, -105.0, now)) }
    }

    @Test
    fun `facility refresh persists masked centre and round-trips through cache file`() {
        val response = parseFixture<OverpassResponse>("overpass_hospital_police.json")
        val fake = FakeOverpass(response)
        val file = tempCacheFile()
        val repo = FacilityRepository(
            cacheFile = file,
            overpassApi = fake,
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )

        runBlocking {
            val job = repo.refreshInBackground(40.1234, -105.0499)
            job.join()
        }

        assertTrue(file.exists())
        // GET-style query carries masked coordinates and both amenity filters
        val query = fake.lastQuery!!
        assertTrue(query.contains("amenity\"=\"hospital"))
        assertTrue(query.contains("amenity\"=\"police"))
        assertTrue(query.contains("around:80000"))
        assertTrue(query.contains("around:40000"))

        val cached = moshi.adapter(FacilityCacheDto::class.java).fromJson(file.readText())!!
        assertEquals(163, cached.facilities.size)
        assertEquals(
            PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(40.1234),
            cached.centerLat,
            0.0001
        )
        assertTrue(cached.fetchedAtEpochMs > 0)

        // A fresh repository instance reads the same cache back from disk
        val repo2 = FacilityRepository(
            cacheFile = file,
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )
        val nearest = runBlocking { repo2.nearest(40.1234, -105.0499) }
        assertEquals(5, nearest.size)
        assertTrue(nearest.all { it.distanceKm >= 0.0 })
    }

    @Test
    fun `facility refresh persists an empty result so it is not re-queried`() {
        val file = tempCacheFile()
        val repo = FacilityRepository(
            cacheFile = file,
            overpassApi = FakeOverpass(OverpassResponse()),
            overpassFallbackApi = FakeOverpass(OverpassResponse())
        )

        runBlocking {
            assertTrue(repo.isStale(40.0, -105.0))
            repo.refreshInBackground(40.0, -105.0).join()
            assertFalse(repo.isStale(40.0, -105.0))
            assertTrue(repo.nearest(40.0, -105.0).isEmpty())
        }
        assertTrue(file.exists())
        val cached = moshi.adapter(FacilityCacheDto::class.java).fromJson(file.readText())!!
        assertTrue(cached.facilities.isEmpty())
    }

    // ---------- 9. Lightning ----------

    @Test
    fun `blitzortung frames decode and parseStrike matches full json top-level fields`() {
        val framesAdapter = moshi.adapter<List<String>>(
            Types.newParameterizedType(List::class.java, String::class.java)
        )
        val frames = framesAdapter.fromJson(fixtureText("blitzortung_frames.json"))!!
        assertEquals(5, frames.size)

        val mapAdapter = moshi.adapter<Map<String, Any>>(
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
        frames.forEach { frame ->
            val decoded = BlitzortungDecoder.decodeLzw(frame)
            val strike = BlitzortungDecoder.parseStrike(decoded)!!
            assertTrue(strike.latitude in -90.0..90.0)
            assertTrue(strike.longitude in -180.0..180.0)
            assertTrue(strike.timeMs > 1_700_000_000_000L) // ~2026 epoch ms

            // The strike's own keys precede the sig[] station entries in every frame,
            // so the first regex occurrence is the strike (verified against fixture).
            assertTrue(decoded.indexOf("\"sig\"") > decoded.indexOf("\"lat\""))

            val parsed = mapAdapter.fromJson(decoded) as Map<*, *>
            assertEquals(parsed["lat"] as Double, strike.latitude, 1e-6)
            assertEquals(parsed["lon"] as Double, strike.longitude, 1e-6)
            val expectedMs = ((parsed["time"] as Double) / 1_000_000.0).toLong()
            assertTrue(
                "strike timeMs $strike.timeMs vs reference $expectedMs",
                kotlin.math.abs(strike.timeMs - expectedMs) <= 2L
            )

            // Decoding only a 256-char prefix still yields the strike's own fields
            val prefixStrike = BlitzortungDecoder.parseStrike(
                BlitzortungDecoder.decodeLzw(frame, 256)
            )
            assertEquals(strike, prefixStrike)
        }
    }

    @Test
    fun `lightning tracker keeps window prunes and clears on relocation`() {
        val now = 1_800_000_000_000L

        // Nearest-in-window + within-40 count
        val tracker = LightningTracker()
        tracker.updateLocation(40.0, -105.0)
        tracker.onStrike(40.02, -105.0, now - 120_000) // ~2.2 km
        tracker.onStrike(40.08, -105.0, now - 60_000)  // ~8.9 km
        val summary = tracker.summary(now)
        assertNotNull(summary.nearestKm)
        assertTrue(summary.nearestKm!! in 2.0..3.0)
        assertEquals(now - 120_000, summary.nearestStrikeEpochMs)
        assertEquals(2, summary.strikesWithin40Km)

        // Strikes older than 30 min are pruned on summary
        val stale = LightningTracker()
        stale.updateLocation(40.0, -105.0)
        stale.onStrike(40.01, -105.0, now - 31 * 60_000)
        assertNull(stale.summary(now).nearestKm)
        assertEquals(0, stale.summary(now).strikesWithin40Km)

        // Strikes beyond 100 km are ignored entirely
        val far = LightningTracker()
        far.updateLocation(40.0, -105.0)
        far.onStrike(42.0, -105.0, now - 60_000)
        assertNull(far.summary(now).nearestKm)

        // Moving > 5 km clears the buffer; a small move keeps it
        tracker.updateLocation(40.005, -105.0) // ~0.55 km
        assertNotNull(tracker.summary(now).nearestKm)
        tracker.updateLocation(40.5, -105.0) // ~55 km
        assertNull(tracker.summary(now).nearestKm)
    }

    @Test
    fun `lightning hazard tiers id bucket and freshness gates`() {
        val now = 1_800_000_000_000L
        fun summary(km: Double?, strikeMs: Long?) = LightningTracker.LightningSummary(
            nearestKm = km,
            nearestBearingDeg = 45.0,
            nearestStrikeEpochMs = strikeMs,
            strikesWithin40Km = 2
        )

        val close = LightningMonitor.buildLightningHazard(summary(5.0, now - 3 * 60_000), now)!!
        assertEquals(ThreatSeverity.HIGH, close.severity)
        assertEquals(HazardCategory.WEATHER_ALERT, close.category)
        assertEquals("Blitzortung", close.sourceName)
        assertEquals("lightning_${(now - 3 * 60_000) / 1_800_000L}", close.id)
        assertEquals(5.0, close.distanceKm!!, 0.001)
        assertEquals(now - 3 * 60_000 + 30 * 60_000L, close.expiresAtEpochMs)
        assertTrue(close.threatValue > 0)

        val mid = LightningMonitor.buildLightningHazard(summary(12.0, now - 60_000), now)!!
        assertEquals(ThreatSeverity.MODERATE, mid.severity)
        val advisory = LightningMonitor.buildLightningHazard(summary(30.0, now - 60_000), now)!!
        assertEquals(ThreatSeverity.ADVISORY, advisory.severity)

        // Beyond 40 km, stale (>30 min), >5 min future, or empty -> no hazard
        assertNull(LightningMonitor.buildLightningHazard(summary(40.5, now - 60_000), now))
        assertNull(LightningMonitor.buildLightningHazard(summary(30.0, now - 31 * 60_000), now))
        assertNull(LightningMonitor.buildLightningHazard(summary(30.0, now + 6 * 60_000), now))
        assertNull(LightningMonitor.buildLightningHazard(LightningTracker.LightningSummary(null, null, null, 0), now))

        // Clock skew: a strike up to 5 min in the future still counts as fresh
        val skewed = LightningMonitor.buildLightningHazard(summary(30.0, now + 20_000), now)
        assertNotNull(skewed)
        assertEquals(ThreatSeverity.ADVISORY, skewed!!.severity)
    }

    // ---------- 10. Watch payload ----------

    @Test
    fun `watch payload emits gps sec coords and fresh lightning fields`() {
        val nowMs = 1_797_349_200_000L
        val strikeMs = nowMs - 3 * 60_000L
        val gpsSnapshot = testSnapshot(
            LocationPoint(39.7392, -104.9903, "GPS 39.74°N, 104.99°W", isDeviceGps = true)
        )
        val lightning = LightningTracker.LightningSummary(
            nearestKm = 6.4,
            nearestBearingDeg = 45.0,
            nearestStrikeEpochMs = strikeMs,
            strikesWithin40Km = 3
        )

        val json = GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot = gpsSnapshot,
            useImperial = true,
            suspectedTrackerCount = 0,
            nowMs = nowMs,
            lightning = lightning
        )
        assertTrue(json.contains("\"sec\":\"39.73920,-104.99030\""))
        assertTrue(json.contains("\"ltM\":6400"))
        assertTrue(json.contains("\"ltTs\":${strikeMs / 1000}"))
        assertTrue("payload must stay compact", json.length < 512)

        // Manual sector keeps the display name, not coordinates
        val manualJson = GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot = testSnapshot(
                LocationPoint(47.5949, -85.3383, "Example Ridge", "Example Region", "US")
            ),
            useImperial = true,
            suspectedTrackerCount = 0,
            nowMs = nowMs,
            lightning = lightning
        )
        assertTrue(manualJson.contains("\"sec\":\"Example Ridge\""))
    }

    @Test
    fun `watch payload lightning fields gate on distance and age`() {
        val nowMs = 1_797_349_200_000L
        val snapshot = testSnapshot(
            LocationPoint(39.7392, -104.9903, "GPS", isDeviceGps = true)
        )

        fun payloadWith(lightning: LightningTracker.LightningSummary?) =
            GarminWatchPayloadBuilder.buildPayloadJson(
                snapshot = snapshot,
                useImperial = true,
                suspectedTrackerCount = 0,
                nowMs = nowMs,
                lightning = lightning
            )

        // No strikes at all
        assertTrue(payloadWith(null).contains("\"ltM\":-1"))
        assertTrue(payloadWith(null).contains("\"ltTs\":0"))

        // Nearest strike beyond 40 km
        val tooFar = LightningTracker.LightningSummary(41.0, 0.0, nowMs - 60_000, 0)
        assertTrue(payloadWith(tooFar).contains("\"ltM\":-1"))
        assertTrue(payloadWith(tooFar).contains("\"ltTs\":0"))

        // Strike older than 30 minutes
        val stale = LightningTracker.LightningSummary(6.4, 0.0, nowMs - 31 * 60_000, 1)
        assertTrue(payloadWith(stale).contains("\"ltM\":-1"))
        assertTrue(payloadWith(stale).contains("\"ltTs\":0"))

        // Fresh strike just inside the window still reports
        val fresh = LightningTracker.LightningSummary(6.4, 0.0, nowMs - 29 * 60_000, 1)
        assertTrue(payloadWith(fresh).contains("\"ltM\":6400"))

        // Clock skew: 20 s in the future still reports; 6 min in the future does not
        val skewed = LightningTracker.LightningSummary(6.4, 0.0, nowMs + 20_000, 1)
        assertTrue(payloadWith(skewed).contains("\"ltM\":6400"))
        val farFuture = LightningTracker.LightningSummary(6.4, 0.0, nowMs + 6 * 60_000, 1)
        assertTrue(payloadWith(farFuture).contains("\"ltM\":-1"))
        assertTrue(payloadWith(farFuture).contains("\"ltTs\":0"))
    }

    @Test
    fun `watch bridge rebuilds payload per request when lightning provider changes`() {
        val nowMs = System.currentTimeMillis()
        val snapshot = testSnapshot(
            LocationPoint(39.7392, -104.9903, "GPS", isDeviceGps = true)
        )
        val bridge = GarminWatchBridgeServer()
        var providerSummary: LightningTracker.LightningSummary? =
            LightningTracker.LightningSummary(6.4, 45.0, nowMs - 3 * 60_000, 3)
        bridge.updatePayload(snapshot, useImperial = true, suspectedTrackerCount = 0)
        bridge.lightningProvider = { providerSummary }
        bridge.start(18766)
        try {
            assertTrue(bridge.state.value.isRunning)

            fun getBody(): String {
                val conn = java.net.URL("http://127.0.0.1:18766/vigil.json")
                    .openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "GET"
                val body = conn.inputStream.bufferedReader().readText()
                conn.disconnect()
                return body
            }

            val first = getBody()
            assertTrue(first.contains("\"ltM\":6400"))

            // Provider changes between requests; no updatePayload call needed
            providerSummary = LightningTracker.LightningSummary(12.3, 90.0, nowMs - 60_000, 1)
            val second = getBody()
            assertTrue(second.contains("\"ltM\":12300"))
            assertFalse(second == first)

            providerSummary = null
            val third = getBody()
            assertTrue(third.contains("\"ltM\":-1"))
        } finally {
            bridge.stop()
        }
        assertFalse(bridge.state.value.isRunning)
    }
}
