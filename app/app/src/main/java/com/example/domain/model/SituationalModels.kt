package com.example.domain.model

enum class ThreatSeverity(val rank: Int, val label: String) {
    CRITICAL(4, "Critical"),
    HIGH(3, "High"),
    MODERATE(2, "Moderate"),
    ADVISORY(1, "Advisory"),
    NORMAL(0, "Clear")
}

enum class HazardCategory(val label: String) {
    WEATHER_ALERT("Severe Weather"),
    SEISMIC("Seismic"),
    WILDFIRE("Wildfire"),
    STORM("Cyclone / Storm"),
    FLOOD("Flooding"),
    AIR_QUALITY("Air Quality"),
    VOLCANO_GEOPHYSICAL("Geophysical"),
    CBRN_HAZMAT("CBRN & HazMat"),
    PUBLIC_SAFETY("Civil & AMBER"),
    CONFLICT_UNREST("Conflict & Unrest"),
    SPACE_WEATHER("Space & Magnetosphere"),
    CYBER_OUTAGE("Cyber & Outages"),
    COUNTER_TRACKING("Counter-Tracking"),
    AIRSPACE("Airspace / TFR"),
    AGI_FRONTIER("AGI / SI Watch"),
    OTHER("Environmental")
}

enum class ThreatDomain(
    val title: String,
    val subtitle: String,
    val categories: Set<HazardCategory>
) {
    WEATHER_DISASTERS(
        title = "Weather & Disasters",
        subtitle = "NOAA / NWS, Storm, Flood",
        categories = setOf(HazardCategory.WEATHER_ALERT, HazardCategory.STORM, HazardCategory.FLOOD)
    ),
    SEISMIC_FIRE(
        title = "Seismic & Wildfire",
        subtitle = "USGS, NASA EONET, Volcano",
        categories = setOf(HazardCategory.SEISMIC, HazardCategory.WILDFIRE, HazardCategory.VOLCANO_GEOPHYSICAL)
    ),
    CBRN_AIR(
        title = "CBRN & Air",
        subtitle = "HazMat, Radiological, AQI",
        categories = setOf(HazardCategory.CBRN_HAZMAT, HazardCategory.AIR_QUALITY, HazardCategory.OTHER)
    ),
    PUBLIC_SAFETY(
        title = "Civil & AMBER",
        subtitle = "EAS, Evacuation, Safety",
        categories = setOf(HazardCategory.PUBLIC_SAFETY, HazardCategory.AIRSPACE)
    ),
    CONFLICT_UNREST(
        title = "Conflict & Unrest",
        subtitle = "Armed Conflict, Civil Unrest",
        categories = setOf(HazardCategory.CONFLICT_UNREST)
    ),
    SPACE_WEATHER(
        title = "Space & Solar",
        subtitle = "Magnetosphere Kp, Flares",
        categories = setOf(HazardCategory.SPACE_WEATHER)
    ),
    CYBER_OUTAGES(
        title = "Cyber & Outages",
        subtitle = "CISA KEV, Tech Outages",
        categories = setOf(HazardCategory.CYBER_OUTAGE)
    ),
    COUNTER_SURVEILLANCE(
        title = "Counter-Tracking",
        subtitle = "BLE Tags, AirTag, Tile",
        categories = setOf(HazardCategory.COUNTER_TRACKING)
    ),
    AGI_SI(
        title = "AGI / SI Progress",
        subtitle = "Forecasts, Papers, Models",
        categories = setOf(HazardCategory.AGI_FRONTIER)
    );

    companion object {
        fun forCategory(category: HazardCategory): ThreatDomain? =
            entries.firstOrNull { category in it.categories }
    }
}

sealed interface NotificationDetailPayload {
    data class HazardDossier(val hazard: HazardEvent) : NotificationDetailPayload
    data object MonitorBrief : NotificationDetailPayload
    data object SirenDiagnostics : NotificationDetailPayload
}

data class ThreatDomainSummary(
    val domain: ThreatDomain,
    val threatValue: Int, // 0..100 potential threat value
    val severity: ThreatSeverity,
    val activeCount: Int,
    val headline: String
)

data class AgiMarketForecast(
    val id: String,
    val question: String,
    val probabilityPercent: Double,
    val bettorCount: Int,
    val url: String
)

data class FrontierModelSignal(
    val modelId: String,
    val likes: Int,
    val trendingScore: Int,
    val downloads: Long,
    val url: String
)

data class AgiPaperSignal(
    val id: String,
    val title: String,
    val summary: String,
    val publishedDate: String,
    val authors: String,
    val url: String
)

data class AgiProgressReport(
    val horizonIndex: Int, // 0..100 live composite progress index
    val summaryLabel: String,
    val nearTermAgiProbPercent: Double?,
    val midTermSiProbPercent: Double?,
    val totalResearchSignals: Int,
    val forecasts: List<AgiMarketForecast>,
    val trendingModels: List<FrontierModelSignal>,
    val papers: List<AgiPaperSignal>,
    val fetchedAtEpochMs: Long
)

data class LocationPoint(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
    val adminArea: String = "",
    val countryCode: String = "",
    val isDeviceGps: Boolean = false
)

data class HourlyConditionPoint(
    val timeIso: String,
    val hourLabel: String,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val uvIndex: Double?,
    val cloudCoverPercent: Int? = null
)

data class DailyConditionPoint(
    val dateIso: String,
    val dayLabel: String,
    val weatherCode: Int,
    val tempMaxC: Double,
    val tempMinC: Double,
    val precipProbMax: Int,
    val uvMax: Double?,
    val sunriseIso: String?,
    val sunsetIso: String?
)

data class OfflineMapSectorStatus(
    val sectorId: String,
    val centerLat: Double,
    val centerLon: Double,
    val displayName: String,
    val radiusMiles: Int = 100,
    val tileCount: Int,
    val sizeBytes: Long,
    val downloadedAtEpochMs: Long,
    val elevationGridCsv: String? = null
)

data class OfflineMapSummary(
    val isDownloading: Boolean = false,
    val progressFraction: Float = 0f,
    val autoDownloadEnabled: Boolean = true,
    val totalTiles: Int = 0,
    val totalBytes: Long = 0L,
    val coveredSectors: List<OfflineMapSectorStatus> = emptyList(),
    val statusNote: String = "Standby"
)

data class LocalConditions(
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val dewPointC: Double? = null,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val windGustsKmh: Double,
    val windDirectionDeg: Int,
    val precipitationMm: Double,
    val cloudCoverPercent: Int,
    val pressureHpa: Double,
    val visibilityMeters: Double?,
    val weatherCode: Int,
    val isDay: Boolean,
    val uvIndex: Double?,
    val elevationMeters: Double? = null,
    val utcOffsetSeconds: Int? = null,
    val sunriseIso: String? = null,
    val sunsetIso: String? = null,
    val sunriseScheduleIsos: List<String> = emptyList(),
    val sunsetScheduleIsos: List<String> = emptyList(),
    val usAqi: Int?,
    val euAqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val ozone: Double?,
    val carbonMonoxide: Double?,
    val dust: Double?,
    val kpIndex: Double? = null,
    val hourlyForecast: List<HourlyConditionPoint>,
    val dailyForecast: List<DailyConditionPoint> = emptyList(),
    val precipitationRateMmH: Double? = null,
    val outlookHistory: OutlookHistory? = null,
    val fetchedAtEpochMs: Long
)

data class OutlookHistory(
    val tempsC24hTo18hAgo: List<Double>,
    val cloudFraction24hAgo: Double,
    val wetShare: Double?
)

data class HazardEvent(
    val id: String,
    val title: String,
    val headline: String,
    val description: String,
    val instruction: String?,
    val category: HazardCategory,
    val severity: ThreatSeverity,
    val sourceName: String,
    val sourceUrl: String?,
    val latitude: Double?,
    val longitude: Double?,
    val distanceKm: Double?,
    val bearingDegrees: Double?,
    val magnitudeOrMetric: String?,
    val threatValue: Int = 0, // 0..100 potential threat value
    val issuedAtEpochMs: Long,
    val expiresAtEpochMs: Long?
)

enum class FacilityType {
    HOSPITAL,
    POLICE
}

data class NearbyFacility(
    val id: Long,
    val type: FacilityType,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
    val bearingDegrees: Double
)

data class FeedStatus(
    val source: String,
    val isHealthy: Boolean,
    val lastUpdatedMs: Long?,
    val note: String
)

data class SituationalSnapshot(
    val location: LocationPoint,
    val radiusKm: Int,
    val conditions: LocalConditions?,
    val hazards: List<HazardEvent>,
    val domainSummaries: List<ThreatDomainSummary> = emptyList(),
    val agiProgress: AgiProgressReport? = null,
    val overallThreatLevel: ThreatSeverity,
    val threatScore: Int,
    val feedStatuses: List<FeedStatus>,
    val isFromOfflineCache: Boolean,
    val lastSyncedEpochMs: Long,
    val nearbyFacilities: List<NearbyFacility> = emptyList()
)

enum class TrackerTrustStatus {
    NEUTRAL,
    WHITELISTED,
    BLACKLISTED
}

data class TrackerRule(
    val trackerId: String,
    val macAddress: String,
    val vendorLabel: String,
    val isBlacklisted: Boolean,
    val addedAtEpochMs: Long
)

data class DetectedTrackerSignal(
    val id: String,
    val vendorLabel: String,
    val macAddress: String,
    val rssi: Int,
    val firstSeenEpochMs: Long,
    val lastSeenEpochMs: Long,
    val sightingCount: Int,
    val firstLat: Double?,
    val firstLon: Double?,
    val lastLat: Double?,
    val lastLon: Double?,
    val maxDistanceMovedKm: Double,
    val separatedFromOwner: Boolean,
    val isSuspectedTracking: Boolean,
    val trustStatus: TrackerTrustStatus = TrackerTrustStatus.NEUTRAL,
    val reason: String
)

data class CounterTrackingState(
    val isEnabled: Boolean = true,
    val isScanning: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val isBluetoothAdapterOn: Boolean = false,
    val trackers: List<DetectedTrackerSignal> = emptyList(),
    val suspectedCount: Int = 0,
    val lastScanEpochMs: Long? = null,
    val statusNote: String = "Continuous BLE background watch standing by"
)

data class GarminWatchBridgeState(
    val isEnabled: Boolean = false,
    val isRunning: Boolean = false,
    val port: Int = 8765,
    val endpointUrl: String = "http://127.0.0.1:8765/vigil.json",
    val servedRequestCount: Int = 0,
    val lastServedEpochMs: Long? = null,
    val lastPayloadBytes: Int = 0,
    val statusNote: String = "Watch bridge stopped (off)"
)

data class UserPreferences(
    val radiusKm: Int = 150,
    val useImperial: Boolean = false,
    val minMagnitude: Double = 2.5,
    val syncIntervalMinutes: Int = 15, // 0 = Manual / Request-Only on-demand
    val persistentMonitorEnabled: Boolean = false,
    val sirenAlertsEnabled: Boolean = true,
    val sirenMinThreatValue: Int = 45,
    val autoDownloadOfflineMaps: Boolean = true,
    val counterTrackingEnabled: Boolean = true,
    val lightningEnabled: Boolean = true,
    val garminBridgeEnabled: Boolean = false,
    val garminBridgePort: Int = 8765,
    val manualLocation: LocationPoint? = null,
    val pinnedLocations: List<LocationPoint> = emptyList(),
    val seenHazardIds: Set<String> = emptySet(),
    val trackerRules: List<TrackerRule> = emptyList()
)
