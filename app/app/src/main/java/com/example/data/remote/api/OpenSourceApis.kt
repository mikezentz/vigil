package com.example.data.remote.api

import com.example.data.remote.dto.CisaKevResponse
import com.example.data.remote.dto.EonetResponse
import com.example.data.remote.dto.FaaTfrResponse
import com.example.data.remote.dto.GdeltDocResponse
import com.example.data.remote.dto.GeocodingResponse
import com.example.data.remote.dto.HuggingFaceModelDto
import com.example.data.remote.dto.ManifoldMarketDto
import com.example.data.remote.dto.NwsAlertsResponse
import com.example.data.remote.dto.NwsObservationResponse
import com.example.data.remote.dto.NwsObservationStationsResponse
import com.example.data.remote.dto.NwsPointResponse
import com.example.data.remote.dto.OpenMeteoAirQualityResponse
import com.example.data.remote.dto.OpenMeteoForecastResponse
import com.example.data.remote.dto.OverpassResponse
import com.example.data.remote.dto.StatuspageIncidentsResponse
import com.example.data.remote.dto.SwpcAlertDto
import com.example.data.remote.dto.UsgsEarthquakeResponse
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

import com.example.data.remote.dto.OpenMeteoElevationResponse

interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String =
            "temperature_2m,relative_humidity_2m,apparent_temperature,dew_point_2m,is_day,precipitation,weather_code,cloud_cover,pressure_msl,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m",
        @Query("hourly") hourly: String =
            "temperature_2m,precipitation_probability,weather_code,wind_speed_10m,visibility,uv_index,cloud_cover",
        @Query("daily") daily: String =
            "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max",
        @Query("forecast_hours") forecastHours: Int = 12,
        @Query("forecast_days") forecastDays: Int = 4,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoForecastResponse

    /** Last 24 hourly values (index 0 = 24 h ago) for the watch's weather outlook. */
    @GET("v1/forecast")
    suspend fun getOutlookHistory(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = "temperature_2m,cloud_cover",
        @Query("past_hours") pastHours: Int = 24,
        @Query("forecast_hours") forecastHours: Int = 1,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoForecastResponse

    /** Hourly precipitation for the last 92 days, used for the local wet-period share. */
    @GET("v1/forecast")
    suspend fun getPrecipitationClimatology(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = "precipitation",
        @Query("past_days") pastDays: Int = 92,
        @Query("forecast_days") forecastDays: Int = 1,
        @Query("timezone") timezone: String = "GMT"
    ): OpenMeteoForecastResponse

    @GET("v1/elevation")
    suspend fun getElevationGrid(
        @Query("latitude") latitudesCsv: String,
        @Query("longitude") longitudesCsv: String
    ): OpenMeteoElevationResponse
}

interface OpenMeteoAirQualityApi {
    @GET("v1/air-quality")
    suspend fun getAirQuality(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String =
            "us_aqi,european_aqi,pm10,pm2_5,carbon_monoxide,ozone,uv_index,dust",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoAirQualityResponse
}

interface OpenMeteoGeocodingApi {
    @GET("v1/search")
    suspend fun searchLocations(
        @Query("name") query: String,
        @Query("count") count: Int = 8,
        @Query("language") language: String = "en",
        @Query("format") format: String = "json"
    ): GeocodingResponse
}

interface UsgsEarthquakeApi {
    @GET("fdsnws/event/1/query")
    suspend fun getRecentEarthquakes(
        @Query("format") format: String = "geojson",
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("maxradiuskm") maxRadiusKm: Int,
        @Query("minmagnitude") minMagnitude: Double = 2.0,
        @Query("orderby") orderBy: String = "time",
        @Query("limit") limit: Int = 25
    ): UsgsEarthquakeResponse
}

interface NwsAlertsApi {
    @GET("alerts/active")
    suspend fun getActiveAlerts(
        @Query("point") point: String,
        @Query("status") status: String = "actual"
    ): Response<NwsAlertsResponse>

    @GET("alerts/active")
    suspend fun getImmediateAlerts(
        @Query("status") status: String = "actual",
        @Query("message_type") messageType: String = "alert",
        @Query("urgency") urgency: String = "Immediate",
        @Query("severity") severity: String = "Extreme,Severe"
    ): Response<NwsAlertsResponse>

    @GET("points/{point}")
    suspend fun getPoint(
        @Path("point", encoded = true) point: String
    ): Response<NwsPointResponse>

    @GET
    suspend fun getObservationStations(
        @Url url: String,
        @Query("limit") limit: Int = 3
    ): Response<NwsObservationStationsResponse>

    @GET("stations/{id}/observations/latest")
    suspend fun getLatestObservation(
        @Path("id") stationId: String
    ): Response<NwsObservationResponse>
}

interface FaaTfrApi {
    @GET("geoserver/TFR/ows")
    suspend fun getTfrFeatures(
        @Query("service") service: String = "WFS",
        @Query("version") version: String = "1.1.0",
        @Query("request") request: String = "GetFeature",
        @Query("typeName") typeName: String = "TFR:V_TFR_LOC",
        @Query("maxFeatures") maxFeatures: Int = 500,
        @Query("outputFormat") outputFormat: String = "application/json",
        @Query("srsname") srsname: String = "EPSG:4326"
    ): FaaTfrResponse
}

interface OverpassApi {
    @GET("api/interpreter")
    suspend fun query(
        @Query("data") data: String
    ): OverpassResponse
}

interface NasaEonetApi {
    @GET("api/v3/events")
    suspend fun getOpenEvents(
        @Query("status") status: String = "open",
        @Query("limit") limit: Int = 60
    ): EonetResponse
}

interface NoaaSwpcApi {
    @GET("products/noaa-planetary-k-index.json")
    suspend fun getPlanetaryKIndex(): ResponseBody

    @GET("products/alerts.json")
    suspend fun getSpaceWeatherAlerts(): List<SwpcAlertDto>
}

interface CisaKevApi {
    @GET("sites/default/files/feeds/known_exploited_vulnerabilities.json")
    suspend fun getKnownExploitedVulnerabilities(): CisaKevResponse
}

interface StatuspageApi {
    @GET("api/v2/incidents.json")
    suspend fun getIncidents(): StatuspageIncidentsResponse
}

interface GdeltDocApi {
    @GET("api/v2/doc/doc")
    suspend fun queryConflictAndUnrest(
        @Query("query") query: String,
        @Query("mode") mode: String = "artlist",
        @Query("maxrecords") maxRecords: Int = 12,
        @Query("format") format: String = "json",
        @Query("sort") sort: String = "DateDesc"
    ): Response<GdeltDocResponse>
}

interface ManifoldMarketsApi {
    @GET("v0/search-markets")
    suspend fun searchMarkets(
        @Query("term") term: String,
        @Query("sort") sort: String = "liquidity",
        @Query("filter") filter: String = "open",
        @Query("limit") limit: Int = 6
    ): List<ManifoldMarketDto>
}

interface HuggingFaceApi {
    @GET("api/models")
    suspend fun getTrendingModels(
        @Query("sort") sort: String = "trendingScore",
        @Query("limit") limit: Int = 8,
        @Query("pipeline_tag") pipelineTag: String = "text-generation"
    ): List<HuggingFaceModelDto>
}

interface ArxivApi {
    @GET("api/query")
    suspend fun searchPapers(
        @Query("search_query") searchQuery: String,
        @Query("sortBy") sortBy: String = "submittedDate",
        @Query("sortOrder") sortOrder: String = "descending",
        @Query("max_results") maxResults: Int = 10
    ): ResponseBody
}
