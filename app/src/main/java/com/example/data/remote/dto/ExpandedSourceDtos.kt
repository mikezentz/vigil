package com.example.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// --- NOAA / NWS Points & Station Observations (weather fallback) ---

@JsonClass(generateAdapter = true)
data class NwsPointResponse(
    @Json(name = "properties") val properties: NwsPointPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsPointPropertiesDto(
    @Json(name = "observationStations") val observationStations: String? = null
)

@JsonClass(generateAdapter = true)
data class NwsObservationStationsResponse(
    @Json(name = "features") val features: List<NwsStationFeatureDto>? = null
)

@JsonClass(generateAdapter = true)
data class NwsStationFeatureDto(
    @Json(name = "properties") val properties: NwsStationPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsStationPropertiesDto(
    @Json(name = "stationIdentifier") val stationIdentifier: String? = null
)

@JsonClass(generateAdapter = true)
data class NwsObservationResponse(
    @Json(name = "properties") val properties: NwsObservationPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsObservationPropertiesDto(
    @Json(name = "timestamp") val timestamp: String? = null,
    @Json(name = "station") val station: String? = null,
    @Json(name = "stationIdentifier") val stationIdentifier: String? = null,
    @Json(name = "textDescription") val textDescription: String? = null,
    @Json(name = "icon") val icon: String? = null,
    @Json(name = "temperature") val temperature: NwsUnitValueDto? = null,
    @Json(name = "dewpoint") val dewpoint: NwsUnitValueDto? = null,
    @Json(name = "windChill") val windChill: NwsUnitValueDto? = null,
    @Json(name = "heatIndex") val heatIndex: NwsUnitValueDto? = null,
    @Json(name = "windSpeed") val windSpeed: NwsUnitValueDto? = null,
    @Json(name = "windGust") val windGust: NwsUnitValueDto? = null,
    @Json(name = "windDirection") val windDirection: NwsUnitValueDto? = null,
    @Json(name = "barometricPressure") val barometricPressure: NwsUnitValueDto? = null,
    @Json(name = "seaLevelPressure") val seaLevelPressure: NwsUnitValueDto? = null,
    @Json(name = "visibility") val visibility: NwsUnitValueDto? = null,
    @Json(name = "relativeHumidity") val relativeHumidity: NwsUnitValueDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsUnitValueDto(
    @Json(name = "unitCode") val unitCode: String? = null,
    @Json(name = "value") val value: Double? = null
)

// --- FAA Temporary Flight Restrictions (WFS GeoJSON) ---

@JsonClass(generateAdapter = true)
data class FaaTfrResponse(
    @Json(name = "features") val features: List<FaaTfrFeatureDto>? = null
)

@JsonClass(generateAdapter = true)
data class FaaTfrFeatureDto(
    @Json(name = "properties") val properties: FaaTfrPropertiesDto? = null,
    @Json(name = "geometry") val geometry: FaaTfrGeometryDto? = null
)

@JsonClass(generateAdapter = true)
data class FaaTfrPropertiesDto(
    @Json(name = "NOTAM_KEY") val notamKey: String? = null,
    @Json(name = "TITLE") val title: String? = null,
    @Json(name = "STATE") val state: String? = null,
    @Json(name = "LEGAL") val legal: String? = null,
    @Json(name = "CNS_LOCATION_ID") val cnsLocationId: String? = null,
    @Json(name = "GID") val gid: Long? = null
)

@JsonClass(generateAdapter = true)
data class FaaTfrGeometryDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "coordinates") val coordinates: Any? = null
)

// --- OpenStreetMap Overpass API (hospitals & police) ---

@JsonClass(generateAdapter = true)
data class OverpassResponse(
    @Json(name = "elements") val elements: List<OverpassElementDto>? = null
)

@JsonClass(generateAdapter = true)
data class OverpassElementDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "id") val id: Long? = null,
    @Json(name = "lat") val lat: Double? = null,
    @Json(name = "lon") val lon: Double? = null,
    @Json(name = "center") val center: OverpassCenterDto? = null,
    @Json(name = "tags") val tags: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class OverpassCenterDto(
    @Json(name = "lat") val lat: Double? = null,
    @Json(name = "lon") val lon: Double? = null
)
