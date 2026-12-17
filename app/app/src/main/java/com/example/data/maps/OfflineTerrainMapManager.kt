package com.example.data.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.local.CachedTerrainSectorEntity
import com.example.data.local.SituationalCacheDao
import com.example.data.remote.NetworkModule
import com.example.domain.model.LocationPoint
import com.example.domain.model.OfflineMapSectorStatus
import com.example.domain.model.OfflineMapSummary
import com.example.domain.util.GeoMath
import com.example.domain.util.PrivacyRequestSanitizer
import com.example.domain.util.SlippyTileMath
import com.example.domain.util.TileCoord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.util.Locale
import kotlin.math.cos

class OfflineTerrainMapManager(
    context: Context,
    private val cacheDao: SituationalCacheDao
) {
    private val tileRootDir = File(context.filesDir, "terrain_tiles").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadMutex = Mutex()

    private val _mapSummary = MutableStateFlow(OfflineMapSummary())
    val mapSummary: StateFlow<OfflineMapSummary> = _mapSummary.asStateFlow()

    init {
        scope.launch {
            cacheDao.observeTerrainSectors().collect { entities ->
                val sectors = entities.map { it.toDomain() }
                val (diskTiles, diskBytes) = scanDiskCacheStats()
                _mapSummary.update { current ->
                    current.copy(
                        totalTiles = maxOf(diskTiles, sectors.sumOf { it.tileCount }),
                        totalBytes = maxOf(diskBytes, sectors.sumOf { it.sizeBytes }),
                        coveredSectors = sectors,
                        statusNote = when {
                            current.isDownloading -> current.statusNote
                            sectors.isNotEmpty() -> "${sectors.size} sector(s) cached • 100-mi radius"
                            else -> "Waiting for first location fix"
                        }
                    )
                }
            }
        }
    }

    suspend fun ensureSectorCached(
        location: LocationPoint,
        autoDownloadEnabled: Boolean,
        forceRefresh: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (!autoDownloadEnabled && !forceRefresh) return@withContext
        val existingSectors = cacheDao.getTerrainSectorsOnce()
        val now = System.currentTimeMillis()
        val maxAgeMs = 14L * 24L * 3_600_000L

        val alreadyCovered = existingSectors.any { sector ->
            val distKm = GeoMath.haversineDistanceKm(
                sector.centerLat,
                sector.centerLon,
                location.latitude,
                location.longitude
            )
            distKm <= 18.0 && (now - sector.downloadedAtEpochMs) < maxAgeMs
        }
        if (alreadyCovered && !forceRefresh) {
            return@withContext
        }

        downloadMutex.withLock {
            // Re-check inside lock
            val recheck = cacheDao.getTerrainSectorsOnce().any { sector ->
                GeoMath.haversineDistanceKm(
                    sector.centerLat,
                    sector.centerLon,
                    location.latitude,
                    location.longitude
                ) <= 18.0 && (now - sector.downloadedAtEpochMs) < maxAgeMs
            }
            if (recheck && !forceRefresh) return@withLock

            val plan = SlippyTileMath.buildDownloadPlanFor100Miles(
                lat = location.latitude,
                lon = location.longitude
            )
            if (plan.isEmpty()) return@withLock

            _mapSummary.update {
                it.copy(
                    isDownloading = true,
                    progressFraction = 0.05f,
                    statusNote = "Caching 100-mi terrain around ${location.displayName}..."
                )
            }

            // 1. Fetch 5x5 regional elevation matrix spanning +/- 100 miles
            val elevationCsv = fetchRegionalElevationCsv(location.latitude, location.longitude)

            // 2. Download OpenTopoMap / OSM terrain PNG tiles concurrently
            val semaphore = Semaphore(4)
            var completed = 0
            var succeeded = 0
            var sectorBytes = 0L

            coroutineScope {
                plan.map { coord ->
                    async {
                        semaphore.withPermit {
                            val bytes = ensureTileFile(coord, forceRefresh)
                            synchronized(this@OfflineTerrainMapManager) {
                                completed++
                                if (bytes > 0L) {
                                    succeeded++
                                    sectorBytes += bytes
                                }
                                if (completed % 6 == 0 || completed == plan.size) {
                                    val fraction = (completed.toFloat() / plan.size.toFloat()).coerceIn(0.05f, 1f)
                                    _mapSummary.update {
                                        it.copy(
                                            isDownloading = true,
                                            progressFraction = fraction,
                                            statusNote = "Terrain cache $completed/${plan.size} tiles (${location.displayName})"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            if (succeeded > 0 || elevationCsv != null) {
                val sectorId = String.format(Locale.US, "%.2f_%.2f", location.latitude, location.longitude)
                cacheDao.upsertTerrainSector(
                    CachedTerrainSectorEntity(
                        sectorId = sectorId,
                        centerLat = location.latitude,
                        centerLon = location.longitude,
                        displayName = location.displayName,
                        radiusMiles = 100,
                        tileCount = succeeded,
                        sizeBytes = sectorBytes,
                        downloadedAtEpochMs = System.currentTimeMillis(),
                        elevationGridCsv = elevationCsv
                    )
                )
            }

            val (diskTiles, diskBytes) = scanDiskCacheStats()
            _mapSummary.update {
                it.copy(
                    isDownloading = false,
                    progressFraction = 1f,
                    totalTiles = maxOf(diskTiles, it.totalTiles),
                    totalBytes = maxOf(diskBytes, it.totalBytes),
                    statusNote = if (succeeded > 0) {
                        "100-mi offline terrain ready ($succeeded tiles)"
                    } else {
                        "Elevation grid saved (tile server offline)"
                    }
                )
            }
        }
    }

    fun loadTileBitmap(z: Int, x: Int, y: Int): Bitmap? {
        val file = tileFile(z, x, y)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    suspend fun clearCachedMaps() = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            tileRootDir.deleteRecursively()
            tileRootDir.mkdirs()
            cacheDao.clearTerrainSectors()
            _mapSummary.update {
                it.copy(
                    isDownloading = false,
                    progressFraction = 0f,
                    totalTiles = 0,
                    totalBytes = 0L,
                    coveredSectors = emptyList(),
                    statusNote = "Offline map cache cleared"
                )
            }
        }
    }

    private fun ensureTileFile(coord: TileCoord, forceRefresh: Boolean): Long {
        val target = tileFile(coord.z, coord.x, coord.y)
        if (target.exists() && target.length() > 100L && !forceRefresh) {
            return target.length()
        }
        target.parentFile?.mkdirs()

        val urls = listOf(
            "https://tile.opentopomap.org/${coord.z}/${coord.x}/${coord.y}.png",
            "https://tile.openstreetmap.org/${coord.z}/${coord.x}/${coord.y}.png"
        )
        for (url in urls) {
            val result = runCatching {
                val request = Request.Builder().url(url).build()
                NetworkModule.tileClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use 0L
                    val bodyBytes = resp.body?.bytes() ?: return@use 0L
                    if (bodyBytes.size < 100) return@use 0L
                    target.writeBytes(bodyBytes)
                    bodyBytes.size.toLong()
                }
            }.getOrDefault(0L)
            if (result > 0L) return result
        }
        return 0L
    }

    private suspend fun fetchRegionalElevationCsv(lat: Double, lon: Double): String? {
        val maskedLat = PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(lat)
        val maskedLon = PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(lon)
        val dLat = SlippyTileMath.ONE_HUNDRED_MILES_KM / 111.32
        val cosLat = cos(Math.toRadians(maskedLat)).coerceAtLeast(0.15)
        val dLon = SlippyTileMath.ONE_HUNDRED_MILES_KM / (111.32 * cosLat)

        val lats = mutableListOf<String>()
        val lons = mutableListOf<String>()
        for (row in -2..2) {
            for (col in -2..2) {
                val pLat = (maskedLat + (row / 2.0) * dLat).coerceIn(-89.9, 89.9)
                val pLon = ((maskedLon + (col / 2.0) * dLon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
                lats += String.format(Locale.US, "%.2f", pLat)
                lons += String.format(Locale.US, "%.2f", pLon)
            }
        }
        return runCatching {
            val resp = NetworkModule.forecastApi.getElevationGrid(
                latitudesCsv = lats.joinToString(","),
                longitudesCsv = lons.joinToString(",")
            )
            resp.elevation?.joinToString(",") { String.format(Locale.US, "%.0f", it) }
        }.getOrNull()
    }

    private fun tileFile(z: Int, x: Int, y: Int): File {
        return File(tileRootDir, "$z/$x/$y.png")
    }

    private fun scanDiskCacheStats(): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        tileRootDir.walkTopDown().forEach { f ->
            if (f.isFile && f.extension == "png") {
                count++
                bytes += f.length()
            }
        }
        return count to bytes
    }

    private fun CachedTerrainSectorEntity.toDomain() = OfflineMapSectorStatus(
        sectorId = sectorId,
        centerLat = centerLat,
        centerLon = centerLon,
        displayName = displayName,
        radiusMiles = radiusMiles,
        tileCount = tileCount,
        sizeBytes = sizeBytes,
        downloadedAtEpochMs = downloadedAtEpochMs,
        elevationGridCsv = elevationGridCsv
    )
}
