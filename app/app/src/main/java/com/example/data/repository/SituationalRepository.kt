package com.example.data.repository

import com.example.data.local.CachedSnapshotMetaEntity
import com.example.data.local.SituationalCacheDao
import com.example.data.mapper.RemoteMappers
import com.example.data.mapper.RemoteMappers.toDomain
import com.example.data.mapper.RemoteMappers.toEntity
import com.example.data.remote.NetworkModule
import com.example.data.remote.dto.NwsObservationPropertiesDto
import com.example.data.remote.dto.OpenMeteoAirQualityResponse
import com.example.domain.model.AgiProgressReport
import com.example.domain.model.FeedStatus
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.NearbyFacility
import com.example.domain.model.OutlookHistory
import com.example.domain.util.OutlookInputs
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatSeverity
import com.example.domain.util.PrivacyRequestSanitizer
import com.example.domain.util.ThreatAssessor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

class SituationalRepository(
    private val cacheDao: SituationalCacheDao,
    private val facilityRepository: FacilityRepository? = null
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val conditionsAdapter = moshi.adapter(LocalConditions::class.java)
    private val agiAdapter = moshi.adapter(AgiProgressReport::class.java)

    // Nearest-NWS-station list per masked ~2 km point cell; the /points lookup rarely changes.
    @Volatile
    private var nwsStationCache: Pair<String, List<String>>? = null

    // Local share of wet 6-hour periods per masked ~11 km cell: (cell, fetchedAtMs, share).
    @Volatile
    private var wetShareCache: Triple<String, Long, Double>? = null

    /**
     * Inputs the watch needs for its 6-hour outlook: the last 24 h of temperature and
     * cloud, plus how often it rains here (from the last 92 days, refreshed daily).
     */
    private suspend fun fetchOutlookHistory(
        localLat: Double,
        localLon: Double,
        regionalLat: Double,
        regionalLon: Double,
        nowMs: Long
    ): OutlookHistory? {
        val cell = String.format(Locale.US, "%.1f,%.1f", regionalLat, regionalLon)
        val cachedShare = wetShareCache?.takeIf { it.first == cell }
        val wetShare = if (cachedShare != null && nowMs - cachedShare.second < 24 * 3_600_000L) {
            cachedShare.third
        } else {
            runCatching {
                NetworkModule.forecastApi.getPrecipitationClimatology(regionalLat, regionalLon)
            }.getOrNull()
                ?.hourly?.precipitation
                ?.let { OutlookInputs.wetShare(it) }
                ?.also { wetShareCache = Triple(cell, nowMs, it) }
                ?: cachedShare?.third
        }
        val history = runCatching {
            NetworkModule.forecastApi.getOutlookHistory(localLat, localLon)
        }.getOrNull()
        return OutlookInputs.historyFrom(history, wetShare)
    }

    suspend fun fetchLiveSnapshot(
        location: LocationPoint,
        radiusKm: Int,
        minMagnitude: Double
    ): SituationalSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val feedStatuses = mutableListOf<FeedStatus>()

        val gdeltQuery = PrivacyRequestSanitizer.buildConflictQuery(location)
        val localQueryLat = PrivacyRequestSanitizer.maskCoordinateForLocalWeather(location.latitude)
        val localQueryLon = PrivacyRequestSanitizer.maskCoordinateForLocalWeather(location.longitude)
        val regionalQueryLat = PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(location.latitude)
        val regionalQueryLon = PrivacyRequestSanitizer.maskCoordinateForRegionalHazard(location.longitude)

        // Kick off the Overpass facilities refresh early so it overlaps the feed bundle;
        // it is awaited (bounded) after the bundle resolves.
        val facilityJob: Job? = facilityRepository?.refreshInBackground(
            location.latitude,
            location.longitude
        )

        val bundle = coroutineScope {
            val f = async { runCatching { NetworkModule.forecastApi.getForecast(localQueryLat, localQueryLon) } }
            val aq = async { runCatching { NetworkModule.airQualityApi.getAirQuality(localQueryLat, localQueryLon) } }
            val usgs = async {
                runCatching {
                    NetworkModule.usgsApi.getRecentEarthquakes(
                        latitude = regionalQueryLat,
                        longitude = regionalQueryLon,
                        maxRadiusKm = radiusKm,
                        minMagnitude = minMagnitude
                    )
                }
            }
            val nws = async {
                runCatching {
                    val pt = String.format(Locale.US, "%.2f,%.2f", localQueryLat, localQueryLon)
                    NetworkModule.nwsApi.getActiveAlerts(pt)
                }
            }
            val nwsImmediate = async {
                runCatching { NetworkModule.nwsApi.getImmediateAlerts() }
            }
            val faaTfr = async {
                runCatching { NetworkModule.faaTfrApi.getTfrFeatures() }
            }
            val eonet = async { runCatching { NetworkModule.eonetApi.getOpenEvents() } }
            val kp = async { runCatching { NetworkModule.swpcApi.getPlanetaryKIndex().use { it.string() } } }
            val swpcAlerts = async { runCatching { NetworkModule.swpcApi.getSpaceWeatherAlerts() } }
            val cisa = async { runCatching { NetworkModule.cisaKevApi.getKnownExploitedVulnerabilities() } }
            val cf = async { runCatching { NetworkModule.cloudflareStatusApi.getIncidents() } }
            val gh = async { runCatching { NetworkModule.githubStatusApi.getIncidents() } }
            val gdelt = async { runCatching { NetworkModule.gdeltApi.queryConflictAndUnrest(gdeltQuery) } }
            val manifoldAgi = async { runCatching { NetworkModule.manifoldApi.searchMarkets("AGI") } }
            val manifoldSi = async { runCatching { NetworkModule.manifoldApi.searchMarkets("superintelligence") } }
            val hfModels = async { runCatching { NetworkModule.huggingFaceApi.getTrendingModels() } }
            val arxiv = async {
                runCatching {
                    NetworkModule.arxivApi.searchPapers(
                        searchQuery = "(ti:\"artificial general intelligence\" OR ti:superintelligence OR ti:\"AGI\" OR abs:\"artificial general intelligence\")"
                    ).use { it.string() }
                }
            }

            FetchBundle(
                forecastRes = f.await(),
                aqRes = aq.await(),
                usgsRes = usgs.await(),
                nwsRes = nws.await(),
                nwsImmediateRes = nwsImmediate.await(),
                faaTfrRes = faaTfr.await(),
                eonetRes = eonet.await(),
                kpRes = kp.await(),
                swpcAlertsRes = swpcAlerts.await(),
                cisaRes = cisa.await(),
                cfStatusRes = cf.await(),
                ghStatusRes = gh.await(),
                gdeltRes = gdelt.await(),
                manifoldAgiRes = manifoldAgi.await(),
                manifoldSiRes = manifoldSi.await(),
                hfModelsRes = hfModels.await(),
                arxivXmlRes = arxiv.await()
            )
        }

        val forecastBody = bundle.forecastRes.getOrNull()
        val aqBody = bundle.aqRes.getOrNull()
        val kpIndex = RemoteMappers.extractLatestKpIndexFromJson(bundle.kpRes.getOrNull())

        val cachedMeta = cacheDao.getLatestSnapshotMeta()
        val cachedConditions = cachedMeta?.conditionsJson?.let {
            runCatching { conditionsAdapter.fromJson(it) }.getOrNull()
        }

        // Resolution order: Open-Meteo live -> nearest NWS station observation ->
        // last cached conditions (<= 3 h old, unchanged fetchedAt) -> null.
        var conditions = RemoteMappers.mapConditions(forecastBody, aqBody, kpIndex, now)
        var nwsStationId: String? = null
        var conditionsFromCache = false
        if (conditions == null) {
            val nwsObs = fetchNwsStationObservation(
                localQueryLat, localQueryLon, aqBody, kpIndex, cachedConditions, now
            )
            if (nwsObs != null) {
                conditions = nwsObs.first
                nwsStationId = nwsObs.second
            } else if (cachedConditions != null &&
                now - cachedConditions.fetchedAtEpochMs <= 3 * 3_600_000L
            ) {
                conditions = cachedConditions
                conditionsFromCache = true
            }
        }
        if (conditions != null && !conditionsFromCache) {
            conditions = conditions.copy(
                outlookHistory = fetchOutlookHistory(
                    localQueryLat, localQueryLon, regionalQueryLat, regionalQueryLon, now
                ) ?: cachedConditions?.outlookHistory
            )
        }

        feedStatuses += when {
            nwsStationId != null -> FeedStatus(
                source = "Open-Meteo Weather",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "NWS station $nwsStationId (Open-Meteo unreachable)"
            )
            conditionsFromCache -> {
                val ageMin = ((now - (conditions?.fetchedAtEpochMs ?: now)) / 60_000L).toInt()
                FeedStatus(
                    source = "Open-Meteo Weather",
                    isHealthy = false,
                    lastUpdatedMs = conditions?.fetchedAtEpochMs,
                    note = "Showing conditions from $ageMin min ago"
                )
            }
            else -> FeedStatus(
                source = "Open-Meteo Weather",
                isHealthy = bundle.forecastRes.isSuccess && forecastBody?.current != null,
                lastUpdatedMs = if (bundle.forecastRes.isSuccess) now else null,
                note = if (bundle.forecastRes.isSuccess) "Live conditions" else "Feed unreachable"
            )
        }
        feedStatuses += FeedStatus(
            source = "Open-Meteo Air Quality & Chem",
            isHealthy = bundle.aqRes.isSuccess && aqBody?.current != null,
            lastUpdatedMs = if (bundle.aqRes.isSuccess) now else null,
            note = if (bundle.aqRes.isSuccess) "Particulates, CO, Dust & UV" else "Feed unreachable"
        )

        val hazards = mutableListOf<HazardEvent>()

        // 1. USGS Seismic
        val usgsBody = bundle.usgsRes.getOrNull()
        if (bundle.usgsRes.isSuccess && usgsBody != null) {
            val quakes = usgsBody.features.orEmpty().mapNotNull {
                RemoteMappers.mapUsgsEarthquake(it, location.latitude, location.longitude)
            }
            hazards += quakes
            feedStatuses += FeedStatus(
                source = "USGS Seismic",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "${quakes.size} events in ${radiusKm} km"
            )
        } else {
            feedStatuses += FeedStatus("USGS Seismic", false, null, "Feed unreachable")
        }

        // 2. NOAA / NWS CAP (Weather + Fire + CBRN/HazMat + AMBER/Civil Emergency)
        val nwsResp = bundle.nwsRes.getOrNull()
        if (bundle.nwsRes.isSuccess && nwsResp != null) {
            if (nwsResp.isSuccessful) {
                val nwsAlerts = nwsResp.body()?.features.orEmpty().mapNotNull {
                    RemoteMappers.mapNwsAlert(it, location.latitude, location.longitude)
                }
                hazards += nwsAlerts
                // National immediate/severe alerts (no coordinates sent); point alerts
                // are added first so the dedupe keeps the local version on id clashes.
                val regionalAlerts = bundle.nwsImmediateRes.getOrNull()
                    ?.takeIf { it.isSuccessful }
                    ?.body()?.features.orEmpty()
                    .orEmpty()
                    .mapNotNull {
                        RemoteMappers.mapNwsRegionalAlert(
                            it, location.latitude, location.longitude, radiusKm
                        )
                    }
                hazards += regionalAlerts
                val regionalNote = if (regionalAlerts.isNotEmpty()) {
                    " • ${regionalAlerts.size} regional"
                } else {
                    ""
                }
                feedStatuses += FeedStatus(
                    source = "NOAA / NWS CAP (Weather, EAS, HazMat)",
                    isHealthy = true,
                    lastUpdatedMs = now,
                    note = "${nwsAlerts.size} active bulletins$regionalNote"
                )
            } else if (nwsResp.code() in listOf(400, 404)) {
                feedStatuses += FeedStatus(
                    source = "NOAA / NWS CAP (Weather, EAS, HazMat)",
                    isHealthy = true,
                    lastUpdatedMs = now,
                    note = "US coverage only (outside zone)"
                )
            } else {
                feedStatuses += FeedStatus("NOAA / NWS CAP", false, null, "HTTP ${nwsResp.code()}")
            }
        } else {
            feedStatuses += FeedStatus("NOAA / NWS CAP", false, null, "Feed unreachable")
        }

        // 3. NASA EONET Natural Events
        val eonetBody = bundle.eonetRes.getOrNull()
        if (bundle.eonetRes.isSuccess && eonetBody != null) {
            val events = eonetBody.events.orEmpty().mapNotNull {
                RemoteMappers.mapEonetEvent(it, location.latitude, location.longitude, radiusKm)
            }
            hazards += events
            feedStatuses += FeedStatus(
                source = "NASA EONET",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "${events.size} tracked events nearby"
            )
        } else {
            feedStatuses += FeedStatus("NASA EONET", false, null, "Feed unreachable")
        }

        // 4. NOAA SWPC Space & Magnetosphere Weather
        val swpcAlerts = bundle.swpcAlertsRes.getOrNull()
        if (bundle.swpcAlertsRes.isSuccess && swpcAlerts != null) {
            val mappedSpace = swpcAlerts
                .take(4)
                .mapNotNull { RemoteMappers.mapSwpcAlert(it) }
            hazards += mappedSpace
            feedStatuses += FeedStatus(
                source = "NOAA SWPC Space Weather",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "Kp ${kpIndex?.let { "%.1f".format(it) } ?: "—"} • ${mappedSpace.size} bulletins"
            )
        } else {
            feedStatuses += FeedStatus("NOAA SWPC Space Weather", false, null, "Feed unreachable")
        }

        // 5. CISA Known Exploited Vulnerabilities (Cyber Threats)
        val cisaBody = bundle.cisaRes.getOrNull()
        if (bundle.cisaRes.isSuccess && cisaBody != null) {
            val recentCves = cisaBody.vulnerabilities.orEmpty()
                .sortedByDescending { it.dateAdded.orEmpty() }
                .take(4)
                .mapNotNull { RemoteMappers.mapCisaVulnerability(it) }
            hazards += recentCves
            feedStatuses += FeedStatus(
                source = "CISA KEV Cyber Advisories",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "Latest ${recentCves.size} active CVEs"
            )
        } else {
            feedStatuses += FeedStatus("CISA KEV Cyber Advisories", false, null, "Feed unreachable")
        }

        // 6. Cloudflare & GitHub Infrastructure Outages
        val outageEvents = mutableListOf<HazardEvent>()
        val cfIncidents = bundle.cfStatusRes.getOrNull()?.incidents.orEmpty()
        val ghIncidents = bundle.ghStatusRes.getOrNull()?.incidents.orEmpty()
        outageEvents += cfIncidents.mapNotNull { RemoteMappers.mapStatuspageIncident("Cloudflare", it, now) }
        outageEvents += ghIncidents.mapNotNull { RemoteMappers.mapStatuspageIncident("GitHub", it, now) }
        hazards += outageEvents
        feedStatuses += FeedStatus(
            source = "Tech Infrastructure (Cloudflare & GitHub)",
            isHealthy = bundle.cfStatusRes.isSuccess || bundle.ghStatusRes.isSuccess,
            lastUpdatedMs = if (bundle.cfStatusRes.isSuccess || bundle.ghStatusRes.isSuccess) now else null,
            note = if (outageEvents.isEmpty()) "All core services operational" else "${outageEvents.size} active/recent incidents"
        )

        // 7. GDELT Conflict, Civil Unrest & Public Safety Signals
        val gdeltResp = bundle.gdeltRes.getOrNull()
        if (bundle.gdeltRes.isSuccess && gdeltResp != null && gdeltResp.isSuccessful) {
            val articles = gdeltResp.body()?.articles.orEmpty()
                .distinctBy { it.title?.lowercase(Locale.US)?.take(40) }
                .take(6)
                .mapNotNull { RemoteMappers.mapGdeltArticle(it) }
            hazards += articles
            feedStatuses += FeedStatus(
                source = "GDELT 2.0 Unrest & Conflict",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "${articles.size} live reports"
            )
        } else {
            val gdeltNote = if (gdeltResp?.code() == 429) {
                "Rate-limited (5s cooldown)"
            } else {
                "Feed temporarily throttled"
            }
            feedStatuses += FeedStatus("GDELT 2.0 Unrest & Conflict", false, null, gdeltNote)
        }

        // 8. AGI / Superintelligence Progress Feeds (Manifold Markets, Hugging Face, arXiv)
        val combinedManifold = (bundle.manifoldAgiRes.getOrNull().orEmpty() +
            bundle.manifoldSiRes.getOrNull().orEmpty())
            .mapNotNull { RemoteMappers.mapManifoldMarket(it) }
        val hfSignals = bundle.hfModelsRes.getOrNull().orEmpty()
            .mapNotNull { RemoteMappers.mapHuggingFaceModel(it) }
        val (arxivTotal, arxivPapers) = bundle.arxivXmlRes.getOrNull()
            ?.let { RemoteMappers.parseArxivAtomXml(it) }
            ?: (0 to emptyList())

        feedStatuses += FeedStatus(
            source = "Manifold AGI/SI Markets",
            isHealthy = bundle.manifoldAgiRes.isSuccess || bundle.manifoldSiRes.isSuccess,
            lastUpdatedMs = if (bundle.manifoldAgiRes.isSuccess || bundle.manifoldSiRes.isSuccess) now else null,
            note = "${combinedManifold.distinctBy { it.id }.size} live prediction markets"
        )
        feedStatuses += FeedStatus(
            source = "Hugging Face Frontier Models",
            isHealthy = bundle.hfModelsRes.isSuccess,
            lastUpdatedMs = if (bundle.hfModelsRes.isSuccess) now else null,
            note = "${hfSignals.size} trending open-weight models"
        )
        feedStatuses += FeedStatus(
            source = "arXiv AI/AGI Research",
            isHealthy = bundle.arxivXmlRes.isSuccess && arxivPapers.isNotEmpty(),
            lastUpdatedMs = if (bundle.arxivXmlRes.isSuccess) now else null,
            note = if (arxivTotal > 0) "$arxivTotal indexed works" else "Feed unreachable"
        )

        val agiProgress = RemoteMappers.buildAgiProgressReport(
            forecasts = combinedManifold,
            trendingModels = hfSignals,
            totalResearchSignals = arxivTotal,
            papers = arxivPapers,
            fetchedAtEpochMs = now
        )

        if (agiProgress != null) {
            val agiHazardBase = HazardEvent(
                id = "agi_horizon_watch",
                title = "AGI / SI Frontier Watch (${agiProgress.horizonIndex}/100)",
                headline = agiProgress.summaryLabel,
                description = "Live composite of Manifold AGI/SI probabilities, Hugging Face frontier text-generation momentum, and arXiv AGI/superintelligence research.",
                instruction = "Review forecast curves, trending model releases, and recent alignment/capability preprints in the AGI/SI view.",
                category = HazardCategory.AGI_FRONTIER,
                severity = if (agiProgress.horizonIndex >= 65) ThreatSeverity.MODERATE else ThreatSeverity.ADVISORY,
                sourceName = "Manifold • HF • arXiv",
                sourceUrl = agiProgress.forecasts.firstOrNull()?.url ?: "https://manifold.markets/",
                latitude = null,
                longitude = null,
                distanceKm = null,
                bearingDegrees = null,
                magnitudeOrMetric = "Idx ${agiProgress.horizonIndex}",
                issuedAtEpochMs = now,
                expiresAtEpochMs = null
            )
            hazards += agiHazardBase.copy(threatValue = ThreatAssessor.computeHazardThreatValue(agiHazardBase))
        }

        // FAA Temporary Flight Restrictions (national list, no location sent)
        val tfrBody = bundle.faaTfrRes.getOrNull()
        if (bundle.faaTfrRes.isSuccess && tfrBody != null) {
            val tfrEvents = RemoteMappers.collapseToNearestPerId(
                tfrBody.features.orEmpty().mapNotNull {
                    RemoteMappers.mapFaaTfr(it, location.latitude, location.longitude, radiusKm)
                }
            )
            hazards += tfrEvents
            feedStatuses += FeedStatus(
                source = "FAA Flight Restrictions (TFR)",
                isHealthy = true,
                lastUpdatedMs = now,
                note = "${tfrEvents.size} within $radiusKm km"
            )
        } else {
            feedStatuses += FeedStatus("FAA Flight Restrictions (TFR)", false, null, "Feed unreachable")
        }

        // 9. Synthesize local environmental & chemical/particulate anomalies
        val synth = ThreatAssessor.synthesizeEnvironmentalHazards(
            conditions = conditions,
            lat = location.latitude,
            lon = location.longitude,
            nowMs = now
        ).map { it.copy(threatValue = ThreatAssessor.computeHazardThreatValue(it)) }
        hazards += synth

        // Nearest hospital / police from the OpenStreetMap Overpass cache. The refresh
        // was kicked off before the bundle; wait at most 6 s for it (it keeps running
        // past the timeout) so a slow Overpass never stalls the snapshot.
        val nearbyFacilities: List<NearbyFacility> = facilityRepository?.let { repo ->
            facilityJob?.let { job ->
                withTimeoutOrNull(6_000) { job.join() }
            }
            repo.nearest(location.latitude, location.longitude)
        }.orEmpty()
        if (facilityRepository != null) {
            val refreshActive = facilityJob?.isActive == true
            val cachedFetchMs = facilityRepository.lastCachedFetchMs()
            feedStatuses += FeedStatus(
                source = "OpenStreetMap Hospitals & Police",
                isHealthy = nearbyFacilities.isNotEmpty() || refreshActive || cachedFetchMs != null,
                lastUpdatedMs = cachedFetchMs,
                note = when {
                    nearbyFacilities.isNotEmpty() -> "${nearbyFacilities.size} nearby"
                    refreshActive -> "refreshing"
                    cachedFetchMs != null -> {
                        val ageH = ((now - cachedFetchMs) / 3_600_000L).toInt()
                        if (ageH <= 0) "cached <1h ago" else "cached ${ageH}h ago"
                    }
                    else -> "awaiting first fetch"
                }
            )
        }

        val sortedHazards = hazards
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<HazardEvent> { it.threatValue }
                    .thenByDescending { it.severity.rank }
                    .thenBy { it.distanceKm ?: Double.MAX_VALUE }
            )

        val anyLiveFeedSucceeded = feedStatuses.any { it.isHealthy && it.lastUpdatedMs != null }

        if (anyLiveFeedSucceeded) {
            cacheDao.clearHazards()
            cacheDao.insertHazards(sortedHazards.map { it.toEntity(now) })
            cacheDao.upsertSnapshotMeta(
                CachedSnapshotMetaEntity(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    displayName = location.displayName,
                    adminArea = location.adminArea,
                    countryCode = location.countryCode,
                    isDeviceGps = location.isDeviceGps,
                    radiusKm = radiusKm,
                    conditionsJson = conditions?.let { conditionsAdapter.toJson(it) },
                    agiProgressJson = agiProgress?.let { agiAdapter.toJson(it) },
                    syncedAtEpochMs = now
                )
            )

            val (overallSeverity, score) = ThreatAssessor.assessOverall(sortedHazards)
            val domainSummaries = ThreatAssessor.buildDomainSummaries(sortedHazards, conditions, agiProgress)
            return@withContext SituationalSnapshot(
                location = location,
                radiusKm = radiusKm,
                conditions = conditions,
                hazards = sortedHazards,
                domainSummaries = domainSummaries,
                agiProgress = agiProgress,
                overallThreatLevel = overallSeverity,
                threatScore = score,
                feedStatuses = feedStatuses,
                isFromOfflineCache = false,
                lastSyncedEpochMs = now,
                nearbyFacilities = nearbyFacilities
            )
        } else {
            val cached = loadCachedSnapshot()
            if (cached != null) {
                return@withContext cached.copy(feedStatuses = feedStatuses)
            }
            val (overallSeverity, score) = ThreatAssessor.assessOverall(emptyList())
            return@withContext SituationalSnapshot(
                location = location,
                radiusKm = radiusKm,
                conditions = null,
                hazards = emptyList(),
                domainSummaries = ThreatAssessor.buildDomainSummaries(emptyList(), null, null),
                agiProgress = null,
                overallThreatLevel = overallSeverity,
                threatScore = score,
                feedStatuses = feedStatuses,
                isFromOfflineCache = true,
                lastSyncedEpochMs = now
            )
        }
    }

    suspend fun loadCachedSnapshot(): SituationalSnapshot? = withContext(Dispatchers.IO) {
        val meta = cacheDao.getLatestSnapshotMeta() ?: return@withContext null
        val cachedHazards = cacheDao.getHazardsOnce().map { it.toDomain() }
        val conditions = meta.conditionsJson?.let {
            runCatching { conditionsAdapter.fromJson(it) }.getOrNull()
        }
        val agiProgress = meta.agiProgressJson?.let {
            runCatching { agiAdapter.fromJson(it) }.getOrNull()
        }
        val (overallSeverity, score) = ThreatAssessor.assessOverall(cachedHazards)
        SituationalSnapshot(
            location = LocationPoint(
                latitude = meta.latitude,
                longitude = meta.longitude,
                displayName = meta.displayName,
                adminArea = meta.adminArea,
                countryCode = meta.countryCode,
                isDeviceGps = meta.isDeviceGps
            ),
            radiusKm = meta.radiusKm,
            conditions = conditions,
            hazards = cachedHazards,
            domainSummaries = ThreatAssessor.buildDomainSummaries(cachedHazards, conditions, agiProgress),
            agiProgress = agiProgress,
            overallThreatLevel = overallSeverity,
            threatScore = score,
            feedStatuses = emptyList(),
            isFromOfflineCache = true,
            lastSyncedEpochMs = meta.syncedAtEpochMs,
            nearbyFacilities = facilityRepository
                ?.nearest(meta.latitude, meta.longitude)
                .orEmpty()
        )
    }

    /**
     * NWS fallback for live conditions: resolves the nearest reporting station via
     * api.weather.gov points -> observationStations -> latest observation, and returns
     * the first observation that maps to fresh (< 2 h) conditions. The station-id list
     * is cached in memory per masked ~2 km point cell.
     */
    private suspend fun fetchNwsStationObservation(
        queryLat: Double,
        queryLon: Double,
        airQuality: OpenMeteoAirQualityResponse?,
        kpIndex: Double?,
        carryOver: LocalConditions?,
        nowMs: Long
    ): Pair<LocalConditions, String?>? {
        return runCatching {
            val point = String.format(Locale.US, "%.2f,%.2f", queryLat, queryLon)
            val stationIds = nwsStationCache?.takeIf { it.first == point }?.second
                ?: run {
                    val pointResp = NetworkModule.nwsApi.getPoint(point)
                    if (!pointResp.isSuccessful) return@runCatching null
                    val stationsUrl = pointResp.body()?.properties?.observationStations
                        ?: return@runCatching null
                    val stationsResp = NetworkModule.nwsApi.getObservationStations(
                        stationsUrl, limit = 3
                    )
                    if (!stationsResp.isSuccessful) return@runCatching null
                    val ids = stationsResp.body()?.features.orEmpty()
                        .mapNotNull { it.properties?.stationIdentifier }
                        .filter { it.isNotBlank() }
                    if (ids.isEmpty()) return@runCatching null
                    nwsStationCache = point to ids
                    ids
                }
            for (id in stationIds) {
                val obsResp = runCatching {
                    NetworkModule.nwsApi.getLatestObservation(id)
                }.getOrNull() ?: continue
                if (!obsResp.isSuccessful) continue
                val props: NwsObservationPropertiesDto = obsResp.body()?.properties ?: continue
                val mapped = RemoteMappers.mapNwsObservation(
                    props, airQuality, kpIndex, carryOver, nowMs
                )
                if (mapped != null) return@runCatching mapped to id
            }
            null
        }.getOrNull()
    }

    suspend fun searchLocations(query: String): List<LocationPoint> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        runCatching {
            val resp = NetworkModule.geocodingApi.searchLocations(query.trim())
            resp.results.orEmpty().mapNotNull { RemoteMappers.mapGeocodingResult(it) }
        }.getOrDefault(emptyList())
    }


    private data class FetchBundle(
        val forecastRes: Result<com.example.data.remote.dto.OpenMeteoForecastResponse>,
        val aqRes: Result<com.example.data.remote.dto.OpenMeteoAirQualityResponse>,
        val usgsRes: Result<com.example.data.remote.dto.UsgsEarthquakeResponse>,
        val nwsRes: Result<retrofit2.Response<com.example.data.remote.dto.NwsAlertsResponse>>,
        val nwsImmediateRes: Result<retrofit2.Response<com.example.data.remote.dto.NwsAlertsResponse>>,
        val faaTfrRes: Result<com.example.data.remote.dto.FaaTfrResponse>,
        val eonetRes: Result<com.example.data.remote.dto.EonetResponse>,
        val kpRes: Result<String>,
        val swpcAlertsRes: Result<List<com.example.data.remote.dto.SwpcAlertDto>>,
        val cisaRes: Result<com.example.data.remote.dto.CisaKevResponse>,
        val cfStatusRes: Result<com.example.data.remote.dto.StatuspageIncidentsResponse>,
        val ghStatusRes: Result<com.example.data.remote.dto.StatuspageIncidentsResponse>,
        val gdeltRes: Result<retrofit2.Response<com.example.data.remote.dto.GdeltDocResponse>>,
        val manifoldAgiRes: Result<List<com.example.data.remote.dto.ManifoldMarketDto>>,
        val manifoldSiRes: Result<List<com.example.data.remote.dto.ManifoldMarketDto>>,
        val hfModelsRes: Result<List<com.example.data.remote.dto.HuggingFaceModelDto>>,
        val arxivXmlRes: Result<String>
    )
}
