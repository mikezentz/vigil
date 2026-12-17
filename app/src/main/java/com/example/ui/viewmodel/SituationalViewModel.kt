package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.bluetooth.CounterTrackingMonitor
import com.example.data.lightning.LightningMonitor
import com.example.data.local.UserPreferencesDataStore
import com.example.data.location.DeviceLocationProvider
import com.example.data.maps.OfflineTerrainMapManager
import com.example.data.repository.SituationalRepository
import com.example.data.watch.GarminWatchBridgeServer
import com.example.domain.model.CounterTrackingState
import com.example.domain.model.DetectedTrackerSignal
import com.example.domain.model.GarminWatchBridgeState
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.LocationPoint
import com.example.domain.model.NotificationDetailPayload
import com.example.domain.model.OfflineMapSummary
import com.example.domain.model.ReferenceSection
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatDomain
import com.example.domain.model.TrackerRule
import com.example.domain.model.UserPreferences
import com.example.domain.util.ThreatAssessor
import com.example.notifications.NotificationLaunchAction
import com.example.notifications.VigilNotificationManager
import com.example.service.VigilMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SituationalScreenStatus {
    data object NeedsLocation : SituationalScreenStatus
    data object Loading : SituationalScreenStatus
    data object Ready : SituationalScreenStatus
    data class Error(val message: String) : SituationalScreenStatus
}

data class SituationalUiState(
    val status: SituationalScreenStatus = SituationalScreenStatus.Loading,
    val snapshot: SituationalSnapshot? = null,
    val preferences: UserPreferences = UserPreferences(),
    val mapSummary: OfflineMapSummary = OfflineMapSummary(),
    val counterTrackingState: CounterTrackingState = CounterTrackingState(),
    val lightningState: LightningMonitor.LightningState = LightningMonitor.LightningState(),
    val garminBridgeState: GarminWatchBridgeState = GarminWatchBridgeState(),
    val hasLocationPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val hasBluetoothPermission: Boolean = false,
    val isRefreshing: Boolean = false,
    val selectedCategory: HazardCategory? = null,
    val selectedDomain: ThreatDomain? = null,
    val selectedReferenceSection: ReferenceSection? = null,
    val selectedHazard: HazardEvent? = null,
    val activeNotificationDetail: NotificationDetailPayload? = null,
    val pendingNotificationRouteTrigger: Long = 0L,
    val isLocationSheetOpen: Boolean = false,
    val locationSearchQuery: String = "",
    val locationSearchResults: List<LocationPoint> = emptyList(),
    val isSearchingLocations: Boolean = false
)

class SituationalViewModel(
    private val appContext: Context,
    private val repository: SituationalRepository,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val locationProvider: DeviceLocationProvider,
    private val terrainMapManager: OfflineTerrainMapManager,
    private val counterTrackingMonitor: CounterTrackingMonitor,
    private val garminWatchBridge: GarminWatchBridgeServer,
    private val lightningMonitor: LightningMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SituationalUiState(
            hasLocationPermission = locationProvider.hasLocationPermission(),
            hasNotificationPermission = VigilNotificationManager.hasNotificationPermission(appContext),
            hasBluetoothPermission = counterTrackingMonitor.hasBluetoothScanPermission()
        )
    )
    val uiState: StateFlow<SituationalUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var refreshJob: Job? = null
    private var autoSyncJob: Job? = null
    private var isAppInForeground: Boolean = true

    init {
        counterTrackingMonitor.setOnSuspectedTrackerListener { hazard ->
            viewModelScope.launch {
                val prefs = _uiState.value.preferences
                if (prefs.sirenAlertsEnabled) {
                    VigilNotificationManager.postSirenAlert(appContext, hazard, prefs.useImperial)
                }
                _uiState.update { state ->
                    val snap = state.snapshot ?: return@update state
                    val merged = (listOf(hazard) + snap.hazards).distinctBy { it.id }
                        .sortedByDescending { it.threatValue }
                    val (sev, score) = ThreatAssessor.assessOverall(merged)
                    state.copy(
                        snapshot = snap.copy(
                            hazards = merged,
                            domainSummaries = ThreatAssessor.buildDomainSummaries(
                                merged,
                                snap.conditions,
                                snap.agiProgress
                            ),
                            overallThreatLevel = sev,
                            threatScore = score
                        )
                    )
                }
            }
        }

        viewModelScope.launch {
            preferencesDataStore.preferencesFlow.collect { prefs ->
                val previousInterval = _uiState.value.preferences.syncIntervalMinutes
                _uiState.update { it.copy(preferences = prefs) }
                counterTrackingMonitor.updateTrackerRules(prefs.trackerRules)
                counterTrackingMonitor.ensureContinuousMonitoring(prefs.counterTrackingEnabled)
                syncLightningRunState(prefs)
                garminWatchBridge.setEnabled(prefs.garminBridgeEnabled, prefs.garminBridgePort)
                garminWatchBridge.updatePayload(
                    snapshot = _uiState.value.snapshot,
                    useImperial = prefs.useImperial,
                    suspectedTrackerCount = _uiState.value.counterTrackingState.suspectedCount
                )
                if (previousInterval != prefs.syncIntervalMinutes || autoSyncJob == null) {
                    scheduleAutoSyncLoop(prefs.syncIntervalMinutes)
                }
                syncForegroundServiceState(prefs)
            }
        }

        viewModelScope.launch {
            terrainMapManager.mapSummary.collect { summary ->
                _uiState.update {
                    it.copy(mapSummary = summary.copy(autoDownloadEnabled = it.preferences.autoDownloadOfflineMaps))
                }
            }
        }

        viewModelScope.launch {
            counterTrackingMonitor.state.collect { bleState ->
                _uiState.update {
                    it.copy(
                        counterTrackingState = bleState,
                        hasBluetoothPermission = bleState.hasBluetoothPermission
                    )
                }
                val current = _uiState.value
                garminWatchBridge.updatePayload(
                    snapshot = current.snapshot,
                    useImperial = current.preferences.useImperial,
                    suspectedTrackerCount = bleState.suspectedCount
                )
            }
        }

        viewModelScope.launch {
            lightningMonitor.state.collect { lightningState ->
                _uiState.update { it.copy(lightningState = lightningState) }
            }
        }

        viewModelScope.launch {
            garminWatchBridge.state.collect { bridgeState ->
                _uiState.update { it.copy(garminBridgeState = bridgeState) }
            }
        }

        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val prefs = preferencesDataStore.preferencesFlow.first()
            val hasLoc = locationProvider.hasLocationPermission()
            val hasNotif = VigilNotificationManager.hasNotificationPermission(appContext)
            val hasBle = counterTrackingMonitor.hasBluetoothScanPermission()
            _uiState.update {
                it.copy(
                    hasLocationPermission = hasLoc,
                    hasNotificationPermission = hasNotif,
                    hasBluetoothPermission = hasBle,
                    preferences = prefs
                )
            }

            val cached = repository.loadCachedSnapshot()
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        snapshot = cached,
                        status = SituationalScreenStatus.Ready
                    )
                }
                garminWatchBridge.updatePayload(
                    snapshot = cached,
                    useImperial = prefs.useImperial,
                    suspectedTrackerCount = _uiState.value.counterTrackingState.suspectedCount
                )
                syncForegroundServiceState(prefs)
            }

            if (prefs.manualLocation != null || hasLoc) {
                refreshNow()
            } else if (cached == null) {
                _uiState.update { it.copy(status = SituationalScreenStatus.NeedsLocation) }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            viewModelScope.launch {
                preferencesDataStore.setManualLocation(null)
                refreshNow()
            }
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasNotificationPermission = granted) }
        syncForegroundServiceState(_uiState.value.preferences)
    }

    fun onBluetoothPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasBluetoothPermission = granted) }
        if (granted) {
            counterTrackingMonitor.ensureContinuousMonitoring(_uiState.value.preferences.counterTrackingEnabled)
            counterTrackingMonitor.triggerScanSweep(_uiState.value.preferences.counterTrackingEnabled)
        }
    }

    fun refreshNow() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val currentState = _uiState.value
            val prefs = currentState.preferences
            val hasPerm = locationProvider.hasLocationPermission()
            _uiState.update {
                it.copy(
                    hasLocationPermission = hasPerm,
                    hasNotificationPermission = VigilNotificationManager.hasNotificationPermission(appContext),
                    hasBluetoothPermission = counterTrackingMonitor.hasBluetoothScanPermission(),
                    isRefreshing = true,
                    status = if (it.snapshot == null) SituationalScreenStatus.Loading else it.status
                )
            }

            val targetLocation = when {
                prefs.manualLocation != null -> prefs.manualLocation
                hasPerm -> locationProvider.getCurrentDeviceLocation() ?: currentState.snapshot?.location
                else -> currentState.snapshot?.location
            }

            if (targetLocation == null) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        status = if (hasPerm) {
                            SituationalScreenStatus.Error(
                                "Unable to acquire GPS fix yet. Search a city or retry location lock."
                            )
                        } else {
                            SituationalScreenStatus.NeedsLocation
                        }
                    )
                }
                return@launch
            }

            counterTrackingMonitor.updateLocation(targetLocation)
            lightningMonitor.updateLocation(targetLocation)
            counterTrackingMonitor.triggerScanSweep(prefs.counterTrackingEnabled)

            // Automatically cache 100-mile offline terrain map in background when enabled
            launch {
                terrainMapManager.ensureSectorCached(
                    location = targetLocation,
                    autoDownloadEnabled = prefs.autoDownloadOfflineMaps
                )
            }

            val result = runCatching {
                repository.fetchLiveSnapshot(
                    location = targetLocation,
                    radiusKm = prefs.radiusKm,
                    minMagnitude = prefs.minMagnitude
                )
            }

            result.onSuccess { snapshot ->
                val trackerHazards = counterTrackingMonitor.getCurrentSuspectedHazards()
                val mergedHazards = (trackerHazards +
                    listOfNotNull(lightningMonitor.currentHazard()) + snapshot.hazards)
                    .distinctBy { it.id }
                    .sortedWith(
                        compareByDescending<HazardEvent> { it.threatValue }
                            .thenByDescending { it.severity.rank }
                    )
                val (sev, score) = ThreatAssessor.assessOverall(mergedHazards)
                val finalSnapshot = snapshot.copy(
                    hazards = mergedHazards,
                    domainSummaries = ThreatAssessor.buildDomainSummaries(
                        mergedHazards,
                        snapshot.conditions,
                        snapshot.agiProgress
                    ),
                    overallThreatLevel = sev,
                    threatScore = score
                )

                _uiState.update {
                    it.copy(
                        snapshot = finalSnapshot,
                        status = SituationalScreenStatus.Ready,
                        isRefreshing = false
                    )
                }

                val latestPrefs = _uiState.value.preferences
                garminWatchBridge.updatePayload(
                    snapshot = finalSnapshot,
                    useImperial = latestPrefs.useImperial,
                    suspectedTrackerCount = _uiState.value.counterTrackingState.suspectedCount
                )
                if (latestPrefs.persistentMonitorEnabled) {
                    VigilNotificationManager.updatePersistentNotification(
                        context = appContext,
                        snapshot = finalSnapshot,
                        syncIntervalMinutes = latestPrefs.syncIntervalMinutes
                    )
                }
                VigilNotificationManager.evaluateAndNotifyNewThreats(
                    context = appContext,
                    snapshot = finalSnapshot,
                    preferences = latestPrefs,
                    preferencesDataStore = preferencesDataStore
                )
                syncForegroundServiceState(latestPrefs)
                scheduleAutoSyncLoop(latestPrefs.syncIntervalMinutes)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        status = if (it.snapshot != null) {
                            SituationalScreenStatus.Ready
                        } else {
                            SituationalScreenStatus.Error(
                                err.localizedMessage ?: "Failed to connect to open-source feeds."
                            )
                        }
                    )
                }
            }
        }
    }

    private fun syncForegroundServiceState(prefs: UserPreferences) {
        val hasNotif = VigilNotificationManager.hasNotificationPermission(appContext)
        if (prefs.persistentMonitorEnabled && hasNotif && _uiState.value.snapshot != null) {
            VigilMonitorService.startOrUpdate(appContext)
        } else if (!prefs.persistentMonitorEnabled) {
            VigilMonitorService.stop(appContext)
        }
    }

    // Lightning may only run while the app is foregrounded, or in the background
    // when the persistent monitor service keeps the process alive.
    private fun syncLightningRunState(prefs: UserPreferences) {
        lightningMonitor.ensureRunning(
            prefs.lightningEnabled && (isAppInForeground || prefs.persistentMonitorEnabled)
        )
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            _uiState.update {
                it.copy(
                    hasNotificationPermission = VigilNotificationManager.hasNotificationPermission(appContext),
                    hasBluetoothPermission = counterTrackingMonitor.hasBluetoothScanPermission()
                )
            }
            syncLightningRunState(_uiState.value.preferences)
            val intervalMinutes = _uiState.value.preferences.syncIntervalMinutes
            if (intervalMinutes <= 0) {
                autoSyncJob?.cancel()
                autoSyncJob = null
                return
            }
            val intervalMs = intervalMinutes * 60_000L
            val lastSynced = _uiState.value.snapshot?.lastSyncedEpochMs ?: 0L
            val canSync = _uiState.value.preferences.manualLocation != null || locationProvider.hasLocationPermission()
            if (canSync && lastSynced > 0L && (System.currentTimeMillis() - lastSynced) >= intervalMs) {
                refreshNow()
            } else {
                scheduleAutoSyncLoop(intervalMinutes)
            }
        } else {
            autoSyncJob?.cancel()
            autoSyncJob = null
            syncLightningRunState(_uiState.value.preferences)
        }
    }

    private fun scheduleAutoSyncLoop(intervalMinutes: Int) {
        autoSyncJob?.cancel()
        autoSyncJob = null
        if (!isAppInForeground || intervalMinutes <= 0) return
        val intervalMs = intervalMinutes * 60_000L
        autoSyncJob = viewModelScope.launch {
            while (true) {
                val lastSynced = _uiState.value.snapshot?.lastSyncedEpochMs ?: System.currentTimeMillis()
                val elapsed = (System.currentTimeMillis() - lastSynced).coerceAtLeast(0L)
                val waitMs = (intervalMs - elapsed).coerceAtLeast(5_000L)
                delay(waitMs)
                val canSync = _uiState.value.preferences.manualLocation != null ||
                    locationProvider.hasLocationPermission()
                if (isAppInForeground && canSync && !_uiState.value.isRefreshing) {
                    refreshNow()
                }
            }
        }
    }

    fun selectCategory(category: HazardCategory?) {
        _uiState.update {
            it.copy(
                selectedCategory = if (it.selectedCategory == category) null else category,
                selectedDomain = null
            )
        }
    }

    fun selectDomain(domain: ThreatDomain?) {
        _uiState.update {
            it.copy(
                selectedDomain = if (it.selectedDomain == domain) null else domain,
                selectedCategory = null
            )
        }
    }

    fun selectReferenceSection(section: ReferenceSection?) {
        _uiState.update { it.copy(selectedReferenceSection = section) }
    }

    fun openHazardDetail(hazard: HazardEvent?) {
        _uiState.update { it.copy(selectedHazard = hazard) }
    }

    fun handleNotificationIntent(intent: Intent?) {
        val action = VigilNotificationManager.parseNotificationIntent(intent) ?: return
        intent?.removeExtra(VigilNotificationManager.EXTRA_NOTIFICATION_TARGET)
        when (action) {
            is NotificationLaunchAction.OpenHazardDetail -> {
                val resolvedHazard = _uiState.value.snapshot?.hazards
                    ?.firstOrNull { it.id == action.hazardId }
                    ?: action.hazard
                val payload = if (resolvedHazard != null) {
                    NotificationDetailPayload.HazardDossier(resolvedHazard)
                } else {
                    NotificationDetailPayload.MonitorBrief
                }
                _uiState.update {
                    it.copy(
                        selectedHazard = null,
                        isLocationSheetOpen = false,
                        activeNotificationDetail = payload,
                        pendingNotificationRouteTrigger = it.pendingNotificationRouteTrigger + 1L
                    )
                }
            }
            NotificationLaunchAction.OpenMonitorBrief -> {
                _uiState.update {
                    it.copy(
                        selectedHazard = null,
                        isLocationSheetOpen = false,
                        activeNotificationDetail = NotificationDetailPayload.MonitorBrief,
                        pendingNotificationRouteTrigger = it.pendingNotificationRouteTrigger + 1L
                    )
                }
            }
            NotificationLaunchAction.OpenSirenDiagnostics -> {
                _uiState.update {
                    it.copy(
                        selectedHazard = null,
                        isLocationSheetOpen = false,
                        activeNotificationDetail = NotificationDetailPayload.SirenDiagnostics,
                        pendingNotificationRouteTrigger = it.pendingNotificationRouteTrigger + 1L
                    )
                }
            }
        }
    }

    fun openNotificationHazardDetail(hazard: HazardEvent) {
        _uiState.update {
            it.copy(
                activeNotificationDetail = NotificationDetailPayload.HazardDossier(hazard)
            )
        }
    }

    fun consumePendingNotificationNavigation() {
        _uiState.update { it.copy(pendingNotificationRouteTrigger = 0L) }
    }

    fun dismissNotificationDetail() {
        _uiState.update {
            it.copy(
                activeNotificationDetail = null,
                pendingNotificationRouteTrigger = 0L
            )
        }
    }

    fun setLocationSheetOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isLocationSheetOpen = open,
                locationSearchQuery = if (!open) "" else it.locationSearchQuery,
                locationSearchResults = if (!open) emptyList() else it.locationSearchResults
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(locationSearchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(locationSearchResults = emptyList(), isSearchingLocations = false) }
            return
        }
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingLocations = true) }
            delay(280)
            val results = repository.searchLocations(query)
            _uiState.update {
                it.copy(
                    locationSearchResults = results,
                    isSearchingLocations = false
                )
            }
        }
    }

    fun selectManualLocation(location: LocationPoint) {
        viewModelScope.launch {
            preferencesDataStore.setManualLocation(location.copy(isDeviceGps = false))
            _uiState.update {
                it.copy(
                    isLocationSheetOpen = false,
                    locationSearchQuery = "",
                    locationSearchResults = emptyList()
                )
            }
            refreshNow()
        }
    }

    fun useDeviceGpsLocation() {
        viewModelScope.launch {
            preferencesDataStore.setManualLocation(null)
            _uiState.update { it.copy(isLocationSheetOpen = false) }
            refreshNow()
        }
    }

    fun togglePinLocation(location: LocationPoint) {
        viewModelScope.launch {
            preferencesDataStore.togglePinnedLocation(location)
        }
    }

    fun setRadiusKm(radiusKm: Int) {
        viewModelScope.launch {
            preferencesDataStore.setRadiusKm(radiusKm)
            delay(60)
            refreshNow()
        }
    }

    fun setUseImperial(useImperial: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setUseImperial(useImperial)
        }
    }

    fun setMinMagnitude(minMag: Double) {
        viewModelScope.launch {
            preferencesDataStore.setMinMagnitude(minMag)
            delay(60)
            refreshNow()
        }
    }

    fun setSyncIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesDataStore.setSyncIntervalMinutes(minutes)
        }
    }

    fun setPersistentMonitorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setPersistentMonitorEnabled(enabled)
            if (enabled) {
                VigilMonitorService.startOrUpdate(appContext)
            } else {
                VigilMonitorService.stop(appContext)
            }
        }
    }

    fun setSirenAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setSirenAlertsEnabled(enabled)
        }
    }

    fun setSirenMinThreatValue(minThreatValue: Int) {
        viewModelScope.launch {
            preferencesDataStore.setSirenMinThreatValue(minThreatValue)
        }
    }

    fun testSirenAlert() {
        VigilNotificationManager.playTestSiren(appContext)
    }

    fun setAutoDownloadOfflineMaps(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setAutoDownloadOfflineMaps(enabled)
        }
    }

    fun downloadOfflineMapNow() {
        val loc = _uiState.value.snapshot?.location ?: _uiState.value.preferences.manualLocation ?: return
        viewModelScope.launch {
            terrainMapManager.ensureSectorCached(
                location = loc,
                autoDownloadEnabled = true,
                forceRefresh = true
            )
        }
    }

    fun clearOfflineMapCache() {
        viewModelScope.launch {
            terrainMapManager.clearCachedMaps()
        }
    }

    fun setCounterTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setCounterTrackingEnabled(enabled)
            counterTrackingMonitor.ensureContinuousMonitoring(enabled)
        }
    }

    fun setLightningEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setLightningEnabled(enabled)
            syncLightningRunState(_uiState.value.preferences.copy(lightningEnabled = enabled))
        }
    }

    fun setGarminBridgeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setGarminBridgeEnabled(enabled)
            val prefs = _uiState.value.preferences
            garminWatchBridge.setEnabled(enabled, prefs.garminBridgePort)
            garminWatchBridge.updatePayload(
                snapshot = _uiState.value.snapshot,
                useImperial = prefs.useImperial,
                suspectedTrackerCount = _uiState.value.counterTrackingState.suspectedCount
            )
        }
    }

    fun whitelistTracker(tracker: DetectedTrackerSignal) {
        viewModelScope.launch {
            val rule = TrackerRule(
                trackerId = tracker.id,
                macAddress = tracker.macAddress,
                vendorLabel = tracker.vendorLabel,
                isBlacklisted = false,
                addedAtEpochMs = System.currentTimeMillis()
            )
            preferencesDataStore.upsertTrackerRule(rule)
            removeTrackerHazardFromSnapshot("tracker_${tracker.id}")
        }
    }

    fun blacklistTracker(tracker: DetectedTrackerSignal) {
        viewModelScope.launch {
            val rule = TrackerRule(
                trackerId = tracker.id,
                macAddress = tracker.macAddress,
                vendorLabel = tracker.vendorLabel,
                isBlacklisted = true,
                addedAtEpochMs = System.currentTimeMillis()
            )
            preferencesDataStore.upsertTrackerRule(rule)
        }
    }

    fun whitelistHazard(hazard: HazardEvent) {
        val tracker = _uiState.value.counterTrackingState.trackers.firstOrNull {
            "tracker_${it.id}" == hazard.id
        }
        if (tracker != null) {
            whitelistTracker(tracker)
        } else {
            viewModelScope.launch {
                val rawId = hazard.id.removePrefix("tracker_")
                preferencesDataStore.upsertTrackerRule(
                    TrackerRule(
                        trackerId = rawId,
                        macAddress = rawId,
                        vendorLabel = hazard.title,
                        isBlacklisted = false,
                        addedAtEpochMs = System.currentTimeMillis()
                    )
                )
                removeTrackerHazardFromSnapshot(hazard.id)
            }
        }
    }

    fun blacklistHazard(hazard: HazardEvent) {
        val tracker = _uiState.value.counterTrackingState.trackers.firstOrNull {
            "tracker_${it.id}" == hazard.id
        }
        if (tracker != null) {
            blacklistTracker(tracker)
        } else {
            viewModelScope.launch {
                val rawId = hazard.id.removePrefix("tracker_")
                preferencesDataStore.upsertTrackerRule(
                    TrackerRule(
                        trackerId = rawId,
                        macAddress = rawId,
                        vendorLabel = hazard.title,
                        isBlacklisted = true,
                        addedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun removeTrackerRule(rule: TrackerRule) {
        viewModelScope.launch {
            preferencesDataStore.removeTrackerRule(rule.trackerId, rule.macAddress)
        }
    }

    private fun removeTrackerHazardFromSnapshot(hazardId: String) {
        _uiState.update { state ->
            val snap = state.snapshot ?: return@update state
            val updatedHazards = snap.hazards.filterNot { it.id == hazardId }
            val (sev, score) = ThreatAssessor.assessOverall(updatedHazards)
            state.copy(
                snapshot = snap.copy(
                    hazards = updatedHazards,
                    domainSummaries = ThreatAssessor.buildDomainSummaries(
                        updatedHazards,
                        snap.conditions,
                        snap.agiProgress
                    ),
                    overallThreatLevel = sev,
                    threatScore = score
                )
            )
        }
    }

    fun clearBleTrackerLog() {
        counterTrackingMonitor.clearSightings()
    }

    suspend fun loadTileBitmap(z: Int, x: Int, y: Int): Bitmap? = withContext(Dispatchers.IO) {
        terrainMapManager.loadTileBitmap(z, x, y)
    }

    class Factory(
        private val appContext: Context,
        private val repository: SituationalRepository,
        private val preferencesDataStore: UserPreferencesDataStore,
        private val locationProvider: DeviceLocationProvider,
        private val terrainMapManager: OfflineTerrainMapManager,
        private val counterTrackingMonitor: CounterTrackingMonitor,
        private val garminWatchBridge: GarminWatchBridgeServer,
        private val lightningMonitor: LightningMonitor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SituationalViewModel(
                appContext = appContext,
                repository = repository,
                preferencesDataStore = preferencesDataStore,
                locationProvider = locationProvider,
                terrainMapManager = terrainMapManager,
                counterTrackingMonitor = counterTrackingMonitor,
                garminWatchBridge = garminWatchBridge,
                lightningMonitor = lightningMonitor
            ) as T
        }
    }
}
