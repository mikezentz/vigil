package com.example.data.repository

import com.example.data.remote.NetworkModule
import com.example.data.remote.api.OverpassApi
import com.example.data.remote.dto.OverpassResponse
import com.example.domain.model.FacilityType
import com.example.domain.model.NearbyFacility
import com.example.domain.util.GeoMath
import com.example.domain.util.PrivacyRequestSanitizer
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@JsonClass(generateAdapter = true)
data class FacilityCacheDto(
    val centerLat: Double,
    val centerLon: Double,
    val fetchedAtEpochMs: Long,
    val facilities: List<FacilityItem>
) {
    @JsonClass(generateAdapter = true)
    data class FacilityItem(
        val id: Long,
        val type: String,
        val name: String,
        val latitude: Double,
        val longitude: Double
    )
}

/**
 * Caches the nearest OpenStreetMap hospitals & police stations (Overpass API, GET-only)
 * as a JSON file — deliberately NOT in Room so the offline-map index is untouched.
 * The query centre is stored masked (0.1° grid); distances are always recomputed
 * locally against the precise device position.
 */
class FacilityRepository(
    private val cacheFile: File,
    private val overpassApi: OverpassApi = NetworkModule.overpassApi,
    private val overpassFallbackApi: OverpassApi = NetworkModule.overpassFallbackApi
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val cacheAdapter = moshi.adapter(FacilityCacheDto::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val refreshLock = Any()

    @Volatile
    private var refreshJob: Job? = null

    @Volatile
    private var memoryCache: FacilityCacheDto? = null

    @Volatile
    private var cacheLoaded = false

    /**
     * Stale when there is no cache, the cache is older than 24 h, or the precise
     * position is more than 10 km from the masked centre the POIs were fetched for.
     */
    suspend fun isStale(
        latitude: Double,
        longitude: Double,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        ensureLoaded()
        val cache = memoryCache ?: return true
        if (nowMs - cache.fetchedAtEpochMs > 24 * 3_600_000L) return true
        val driftKm = GeoMath.haversineDistanceKm(
            latitude, longitude, cache.centerLat, cache.centerLon
        )
        return driftKm > 10.0
    }

    /** Up to 3 nearest hospitals + 2 nearest police, sorted by distance. */
    suspend fun nearest(latitude: Double, longitude: Double): List<NearbyFacility> {
        ensureLoaded()
        val cache = memoryCache ?: return emptyList()
        val ranked = cache.facilities.mapNotNull { f ->
            val type = runCatching { FacilityType.valueOf(f.type) }.getOrNull() ?: return@mapNotNull null
            NearbyFacility(
                id = f.id,
                type = type,
                name = f.name,
                latitude = f.latitude,
                longitude = f.longitude,
                distanceKm = GeoMath.haversineDistanceKm(latitude, longitude, f.latitude, f.longitude),
                bearingDegrees = GeoMath.bearingDegrees(latitude, longitude, f.latitude, f.longitude)
            )
        }.sortedBy { it.distanceKm }
        return (ranked.filter { it.type == FacilityType.HOSPITAL }.take(3) +
            ranked.filter { it.type == FacilityType.POLICE }.take(2))
            .sortedBy { it.distanceKm }
    }

    suspend fun lastCachedFetchMs(): Long? {
        ensureLoaded()
        return memoryCache?.fetchedAtEpochMs
    }

    /**
     * Launches a cache refresh on this repository's own scope when the cache is stale
     * and no refresh is already running. Returns the active Job so callers can await
     * it briefly; a failed refresh keeps the previous cache.
     */
    fun refreshInBackground(latitude: Double, longitude: Double): Job {
        synchronized(refreshLock) {
            val existing = refreshJob
            if (existing != null && existing.isActive) return existing
        }
        val job = scope.launch {
            if (!isStale(latitude, longitude)) return@launch
            val maskedLat = PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(latitude)
            val maskedLon = PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(longitude)
            val qLat = String.format(Locale.US, "%.1f", maskedLat)
            val qLon = String.format(Locale.US, "%.1f", maskedLon)
            val query = "[out:json][timeout:25];(" +
                "nwr[\"amenity\"=\"hospital\"](around:80000,$qLat,$qLon);" +
                "nwr[\"amenity\"=\"police\"](around:40000,$qLat,$qLon);" +
                ");out center tags 400;"
            val response = runCatching { overpassApi.query(query) }.getOrElse {
                runCatching { overpassFallbackApi.query(query) }.getOrNull()
                    ?: return@launch
            }
            // An empty result is a valid answer (remote backcountry) — persist it so
            // the slow public server is not re-queried on every sync.
            val facilities = parseElements(response)
            persist(
                FacilityCacheDto(
                    centerLat = maskedLat,
                    centerLon = maskedLon,
                    fetchedAtEpochMs = System.currentTimeMillis(),
                    facilities = facilities
                )
            )
        }
        synchronized(refreshLock) { refreshJob = job }
        job.invokeOnCompletion {
            synchronized(refreshLock) {
                if (refreshJob === job) refreshJob = null
            }
        }
        return job
    }

    private suspend fun ensureLoaded() {
        if (cacheLoaded) return
        val parsed = withContext(Dispatchers.IO) {
            runCatching {
                if (cacheFile.exists()) cacheAdapter.fromJson(cacheFile.readText()) else null
            }.getOrNull()
        }
        if (!cacheLoaded) {
            memoryCache = parsed
            cacheLoaded = true
        }
    }

    private fun persist(cache: FacilityCacheDto) {
        memoryCache = cache
        cacheLoaded = true
        runCatching {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(cacheAdapter.toJson(cache))
        }
    }

    internal fun parseElements(response: OverpassResponse): List<FacilityCacheDto.FacilityItem> {
        return response.elements.orEmpty().mapNotNull { el ->
            val tags = el.tags ?: return@mapNotNull null
            val type = when (tags["amenity"]) {
                "hospital" -> FacilityType.HOSPITAL
                "police" -> FacilityType.POLICE
                else -> return@mapNotNull null
            }
            if (type == FacilityType.HOSPITAL && tags["emergency"] == "no") {
                return@mapNotNull null
            }
            val isNode = el.type == "node"
            val lat = if (isNode) el.lat else el.center?.lat
            val lon = if (isNode) el.lon else el.center?.lon
            if (lat == null || lon == null) return@mapNotNull null
            val name = tags["name"]?.takeIf { it.isNotBlank() }
                ?: tags["operator"]?.takeIf { it.isNotBlank() }
                ?: if (type == FacilityType.HOSPITAL) "Hospital" else "Police"
            FacilityCacheDto.FacilityItem(
                id = el.id ?: 0L,
                type = type.name,
                name = name,
                latitude = lat,
                longitude = lon
            )
        }
    }
}
