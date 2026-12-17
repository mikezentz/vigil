package com.example.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// --- USGS Earthquake GeoJSON ---

@JsonClass(generateAdapter = true)
data class UsgsEarthquakeResponse(
    @Json(name = "features") val features: List<UsgsFeatureDto>? = null
)

@JsonClass(generateAdapter = true)
data class UsgsFeatureDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "properties") val properties: UsgsPropertiesDto? = null,
    @Json(name = "geometry") val geometry: UsgsGeometryDto? = null
)

@JsonClass(generateAdapter = true)
data class UsgsPropertiesDto(
    @Json(name = "mag") val mag: Double? = null,
    @Json(name = "place") val place: String? = null,
    @Json(name = "time") val time: Long? = null,
    @Json(name = "updated") val updated: Long? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "tsunami") val tsunami: Int? = null,
    @Json(name = "alert") val alert: String? = null,
    @Json(name = "sig") val sig: Int? = null,
    @Json(name = "title") val title: String? = null
)

@JsonClass(generateAdapter = true)
data class UsgsGeometryDto(
    @Json(name = "coordinates") val coordinates: List<Double?>? = null
)

// --- NOAA / NWS Public Alerts API ---

@JsonClass(generateAdapter = true)
data class NwsAlertsResponse(
    @Json(name = "features") val features: List<NwsFeatureDto>? = null
)

@JsonClass(generateAdapter = true)
data class NwsFeatureDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "properties") val properties: NwsAlertPropertiesDto? = null,
    @Json(name = "geometry") val geometry: NwsGeoJsonGeometryDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsGeoJsonGeometryDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "coordinates") val coordinates: Any? = null
)

@JsonClass(generateAdapter = true)
data class NwsAlertPropertiesDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "areaDesc") val areaDesc: String? = null,
    @Json(name = "sent") val sent: String? = null,
    @Json(name = "effective") val effective: String? = null,
    @Json(name = "expires") val expires: String? = null,
    @Json(name = "severity") val severity: String? = null,
    @Json(name = "certainty") val certainty: String? = null,
    @Json(name = "urgency") val urgency: String? = null,
    @Json(name = "event") val event: String? = null,
    @Json(name = "headline") val headline: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "instruction") val instruction: String? = null
)

// --- NASA EONET v3 Natural Events API ---

@JsonClass(generateAdapter = true)
data class EonetResponse(
    @Json(name = "events") val events: List<EonetEventDto>? = null
)

@JsonClass(generateAdapter = true)
data class EonetEventDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "link") val link: String? = null,
    @Json(name = "categories") val categories: List<EonetCategoryDto>? = null,
    @Json(name = "sources") val sources: List<EonetSourceDto>? = null,
    @Json(name = "geometry") val geometry: List<EonetGeometryDto>? = null
)

@JsonClass(generateAdapter = true)
data class EonetCategoryDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "title") val title: String? = null
)

@JsonClass(generateAdapter = true)
data class EonetSourceDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "url") val url: String? = null
)

@JsonClass(generateAdapter = true)
data class EonetGeometryDto(
    @Json(name = "date") val date: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "coordinates") val coordinates: Any? = null
)

// --- NOAA Space Weather Prediction Center (SWPC) ---

@JsonClass(generateAdapter = true)
data class SwpcAlertDto(
    @Json(name = "product_id") val productId: String? = null,
    @Json(name = "issue_datetime") val issueDatetime: String? = null,
    @Json(name = "message") val message: String? = null
)

// --- CISA Known Exploited Vulnerabilities (KEV) ---

@JsonClass(generateAdapter = true)
data class CisaKevResponse(
    @Json(name = "catalogVersion") val catalogVersion: String? = null,
    @Json(name = "dateReleased") val dateReleased: String? = null,
    @Json(name = "vulnerabilities") val vulnerabilities: List<CisaVulnerabilityDto>? = null
)

@JsonClass(generateAdapter = true)
data class CisaVulnerabilityDto(
    @Json(name = "cveID") val cveId: String? = null,
    @Json(name = "vendorProject") val vendorProject: String? = null,
    @Json(name = "product") val product: String? = null,
    @Json(name = "vulnerabilityName") val vulnerabilityName: String? = null,
    @Json(name = "dateAdded") val dateAdded: String? = null,
    @Json(name = "shortDescription") val shortDescription: String? = null,
    @Json(name = "requiredAction") val requiredAction: String? = null,
    @Json(name = "dueDate") val dueDate: String? = null,
    @Json(name = "knownRansomwareCampaignUse") val knownRansomwareCampaignUse: String? = null
)

// --- Statuspage.io v2 (Cloudflare / GitHub Infrastructure Outages) ---

@JsonClass(generateAdapter = true)
data class StatuspageIncidentsResponse(
    @Json(name = "incidents") val incidents: List<StatuspageIncidentDto>? = null
)

@JsonClass(generateAdapter = true)
data class StatuspageIncidentDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "impact") val impact: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "shortlink") val shortlink: String? = null,
    @Json(name = "incident_updates") val incidentUpdates: List<StatuspageUpdateDto>? = null
)

@JsonClass(generateAdapter = true)
data class StatuspageUpdateDto(
    @Json(name = "body") val body: String? = null
)

// --- GDELT Project 2.0 Doc API (Conflict & Social Unrest) ---

@JsonClass(generateAdapter = true)
data class GdeltDocResponse(
    @Json(name = "articles") val articles: List<GdeltArticleDto>? = null
)

@JsonClass(generateAdapter = true)
data class GdeltArticleDto(
    @Json(name = "url") val url: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "seendate") val seenDate: String? = null,
    @Json(name = "domain") val domain: String? = null,
    @Json(name = "sourcecountry") val sourceCountry: String? = null
)

// --- Manifold Markets Open API (AGI & Superintelligence Forecasts) ---

@JsonClass(generateAdapter = true)
data class ManifoldMarketDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "question") val question: String? = null,
    @Json(name = "probability") val probability: Double? = null,
    @Json(name = "outcomeType") val outcomeType: String? = null,
    @Json(name = "uniqueBettorCount") val uniqueBettorCount: Int? = null,
    @Json(name = "url") val url: String? = null
)

// --- Hugging Face Open Models API ---

@JsonClass(generateAdapter = true)
data class HuggingFaceModelDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "likes") val likes: Int? = null,
    @Json(name = "trendingScore") val trendingScore: Double? = null,
    @Json(name = "downloads") val downloads: Long? = null,
    @Json(name = "tags") val tags: List<String>? = null
)
