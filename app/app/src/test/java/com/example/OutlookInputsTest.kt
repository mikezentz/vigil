package com.example

import com.example.data.lightning.LightningTracker
import com.example.data.mapper.RemoteMappers
import com.example.data.remote.dto.CurrentWeatherDto
import com.example.data.remote.dto.OpenMeteoForecastResponse
import com.example.data.watch.GarminWatchPayloadBuilder
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.OutlookHistory
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatSeverity
import com.example.domain.util.OutlookInputs
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlookInputsTest {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    private fun conditions(history: OutlookHistory?, rate: Double? = 1.2) = LocalConditions(
        temperatureC = -1.44,
        apparentTemperatureC = -5.0,
        dewPointC = -6.06,
        humidityPercent = 70,
        windSpeedKmh = 18.0,
        windGustsKmh = 30.0,
        windDirectionDeg = 225,
        precipitationMm = 0.3,
        cloudCoverPercent = 85,
        pressureHpa = 1013.3,
        visibilityMeters = 9000.0,
        weatherCode = 71,
        isDay = true,
        uvIndex = 1.0,
        usAqi = 40,
        euAqi = 30,
        pm25 = 5.0,
        pm10 = 8.0,
        ozone = 40.0,
        carbonMonoxide = 150.0,
        dust = 1.0,
        hourlyForecast = emptyList(),
        precipitationRateMmH = rate,
        outlookHistory = history,
        fetchedAtEpochMs = 1_797_500_000_000L
    )

    private val history = OutlookHistory(
        tempsC24hTo18hAgo = listOf(0.7, 2.7, 4.0, 4.7, 5.3, 4.9, 4.9),
        cloudFraction24hAgo = 0.1,
        wetShare = 0.054
    )

    @Test
    fun `history block reads the first seven hours of a real 24 hour response`() {
        val json = javaClass.classLoader!!.getResource("openmeteo_outlook_history.json")!!.readText()
        val response = moshi.adapter(OpenMeteoForecastResponse::class.java).fromJson(json)!!
        assertEquals(25, response.hourly!!.temperature2m!!.size)

        val parsed = OutlookInputs.historyFrom(response, wetShare = 0.054)!!
        assertEquals(listOf(0.7, 2.7, 4.0, 4.7, 5.3, 4.9, 4.9), parsed.tempsC24hTo18hAgo)
        assertEquals(0.0, parsed.cloudFraction24hAgo, 0.0001)
        assertEquals(0.054, parsed.wetShare!!, 0.0001)

        assertNull(OutlookInputs.historyFrom(null, 0.1))
        assertNull(OutlookInputs.historyFrom(OpenMeteoForecastResponse(), 0.1))
    }

    @Test
    fun `wet share counts six hour periods with measurable precipitation`() {
        val dry = List(6) { 0.0 }
        val wet = listOf(0.0, 0.1, 0.2, 0.0, 0.0, 0.0)
        val drizzle = listOf(0.1, 0.0, 0.0, 0.0, 0.0, 0.1)
        val series = (List(54) { dry } + List(6) { wet } + List(4) { drizzle }).flatten()
        assertEquals(6.0 / 64.0, OutlookInputs.wetShare(series)!!, 0.0001)

        assertNull(OutlookInputs.wetShare(List(100) { 1.0 }))
        assertEquals(0.9, OutlookInputs.wetShare(List(600) { 1.0 })!!, 0.0001)
        assertEquals(0.01, OutlookInputs.wetShare(List(600) { null })!!, 0.0001)
    }

    @Test
    fun `payload array has eighteen rounded values in the documented order`() {
        val fx = OutlookInputs.payloadArray(conditions(history), latitude = 39.7)!!
        assertEquals(
            listOf(
                -1.4, -6.1, 5.0, 225.0, 0.85, 1.2, 0.1,
                0.7, 2.7, 4.0, 4.7, 5.3, 4.9, 4.9,
                0.05, 1.0, 0.0, 8.3
            ),
            fx
        )
        val south = OutlookInputs.payloadArray(conditions(history.copy(wetShare = null)), -33.9)!!
        assertEquals(OutlookInputs.DEFAULT_WET_SHARE, south[14], 0.0001)
        assertEquals(1.0, south[16], 0.0)

        val calm = OutlookInputs.payloadArray(conditions(history).copy(windSpeedKmh = 1.0), 39.7)!!
        assertEquals(-1.0, calm[3], 0.0)

        assertNull(OutlookInputs.payloadArray(conditions(null), 39.7))
        assertNull(OutlookInputs.payloadArray(null, 39.7))
    }

    @Test
    fun `current precipitation is converted from its interval to an hourly rate`() {
        val response = OpenMeteoForecastResponse(
            current = CurrentWeatherDto(temperature2m = 3.0, precipitation = 0.5, interval = 900)
        )
        val mapped = RemoteMappers.mapConditions(response, null, null, 1_000L)!!
        assertEquals(2.0, mapped.precipitationRateMmH!!, 0.0001)

        val hourly = OpenMeteoForecastResponse(
            current = CurrentWeatherDto(temperature2m = 3.0, precipitation = 0.5, interval = 3600)
        )
        assertEquals(0.5, RemoteMappers.mapConditions(hourly, null, null, 1_000L)!!.precipitationRateMmH!!, 0.0001)
    }

    @Test
    fun `lightning tracker reports closing speed and payload carries storm approach`() {
        val now = 1_797_500_000_000L
        val tracker = LightningTracker()
        tracker.updateLocation(0.0, 0.0)
        // 60 km north 20 min ago, then 45 km north 2 min ago: closing 15 km in 18 min = 50 km/h
        assertTrue(tracker.onStrike(60.0 / 111.195, 0.0, now - 20 * 60_000L))
        assertTrue(tracker.onStrike(45.0 / 111.195, 0.0, now - 2 * 60_000L))
        val summary = tracker.summary(now)
        assertEquals(45.0, summary.nearestKm!!, 0.1)
        assertEquals(50.0, summary.closingKmH!!, 0.5)

        val json = GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot = null, useImperial = false, suspectedTrackerCount = 0,
            nowMs = now, lightning = summary
        )
        assertTrue(json, json.contains("\"ltK\":45.0"))
        assertTrue(json, json.contains("\"ltV\":50.0"))
        // 45 km is outside the 40 km urgent-row range
        assertTrue(json.contains("\"ltM\":-1"))

        val single = LightningTracker()
        single.updateLocation(0.0, 0.0)
        single.onStrike(0.3, 0.0, now - 60_000L)
        assertNull(single.summary(now).closingKmH)

        val none = GarminWatchPayloadBuilder.buildPayloadJson(null, false, 0, now, null)
        assertTrue(none.contains("\"ltK\":-1.0"))
        assertTrue(none.contains("\"ltV\":0.0"))
    }

    @Test
    fun `watch payload includes fx only when outlook history exists`() {
        fun snapshot(c: LocalConditions) = SituationalSnapshot(
            location = LocationPoint(39.7392, -104.9903, "GPS", isDeviceGps = true),
            radiusKm = 150,
            conditions = c,
            hazards = emptyList(),
            overallThreatLevel = ThreatSeverity.NORMAL,
            threatScore = 6,
            feedStatuses = emptyList(),
            isFromOfflineCache = false,
            lastSyncedEpochMs = 1_797_500_000_000L
        )
        val with = GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot(conditions(history)), true, 0, 1_797_500_000_000L
        )
        assertNotNull(with)
        assertTrue(with, with.contains("\"fx\":[-1.4,-6.1,5.0,225.0,0.85,1.2,0.1,0.7,2.7,4.0,4.7,5.3,4.9,4.9,0.05,1.0,0.0,8.3]"))
        assertTrue(with, with.contains("\"wc\":[71]"))
        assertTrue("payload is ${with.length} chars", with.length < 700)

        val without = GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot(conditions(null)), true, 0, 1_797_500_000_000L
        )
        assertFalse(without.contains("\"fx\""))
        assertFalse(without.contains("\"wc\""))
        assertFalse(without.contains("\"cc\""))
    }

    @Test
    fun `hourly cloud forecast is mapped and sent to the watch as cc`() {
        val response = OpenMeteoForecastResponse(
            current = CurrentWeatherDto(temperature2m = 3.0, cloudCover = 38, weatherCode = 1),
            hourly = com.example.data.remote.dto.HourlyWeatherDto(
                time = (16..27).map { "2026-12-17T%02d:00".format(it % 24) },
                cloudCover = listOf(100, 28, 100, 100, 100, 100, 68, 50, 40, 30, 20, 10)
            )
        )
        val mapped = RemoteMappers.mapConditions(response, null, null, 1_000L)!!
        assertEquals(28, mapped.hourlyForecast[1].cloudCoverPercent)
        assertEquals(listOf(100, 28, 100, 100, 100, 100, 68), OutlookInputs.cloudSeries(mapped))

        val json = GarminWatchPayloadBuilder.buildPayloadJson(
            SituationalSnapshot(
                location = LocationPoint(39.7392, -104.9903, "GPS", isDeviceGps = true),
                radiusKm = 150,
                conditions = mapped.copy(outlookHistory = history),
                hazards = emptyList(),
                overallThreatLevel = ThreatSeverity.NORMAL,
                threatScore = 6,
                feedStatuses = emptyList(),
                isFromOfflineCache = false,
                lastSyncedEpochMs = 1_797_500_000_000L
            ),
            true, 0, 1_797_500_000_000L
        )
        assertTrue(json, json.contains("\"cc\":[100,28,100,100,100,100,68]"))

        // No hourly cloud data (e.g. NWS station fallback): cc is left out
        assertNull(OutlookInputs.cloudSeries(conditions(history)))
        assertNull(OutlookInputs.cloudSeries(null))
    }
}
