package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.VigilApplication
import com.example.domain.util.ThreatAssessor
import com.example.notifications.VigilNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class VigilMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshTrigger = Channel<Unit>(Channel.CONFLATED)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as VigilApplication

        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    app.preferencesDataStore.setPersistentMonitorEnabled(false)
                    ServiceCompat.stopForeground(
                        this@VigilMonitorService,
                        ServiceCompat.STOP_FOREGROUND_REMOVE
                    )
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                ensureForegroundStarted(app)
                ensureMonitorLoopRunning(app)
                refreshTrigger.trySend(Unit)
                return START_STICKY
            }
            else -> {
                ensureForegroundStarted(app)
                ensureMonitorLoopRunning(app)
                return START_STICKY
            }
        }
    }

    private fun ensureForegroundStarted(app: VigilApplication) {
        val notification = VigilNotificationManager.buildPersistentNotification(
            context = this,
            snapshot = null,
            syncIntervalMinutes = 0
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                VigilNotificationManager.PERSISTENT_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(
                VigilNotificationManager.PERSISTENT_NOTIFICATION_ID,
                notification
            )
        }

        serviceScope.launch {
            val prefs = app.preferencesDataStore.preferencesFlow.first()
            val cached = app.repository.loadCachedSnapshot()
            if (cached != null) {
                VigilNotificationManager.updatePersistentNotification(
                    context = this@VigilMonitorService,
                    snapshot = cached,
                    syncIntervalMinutes = prefs.syncIntervalMinutes
                )
            }
        }
    }

    private fun ensureMonitorLoopRunning(app: VigilApplication) {
        if (monitorJob?.isActive == true) return
        app.counterTrackingMonitor.setOnSuspectedTrackerListener { hazard ->
            serviceScope.launch {
                val prefs = app.preferencesDataStore.preferencesFlow.first()
                if (prefs.sirenAlertsEnabled) {
                    VigilNotificationManager.postSirenAlert(this@VigilMonitorService, hazard, prefs.useImperial)
                }
            }
        }

        monitorJob = serviceScope.launch {
            while (isActive) {
                val prefs = app.preferencesDataStore.preferencesFlow.first()
                if (!prefs.persistentMonitorEnabled) {
                    ServiceCompat.stopForeground(
                        this@VigilMonitorService,
                        ServiceCompat.STOP_FOREGROUND_REMOVE
                    )
                    stopSelf()
                    break
                }

                val cached = app.repository.loadCachedSnapshot()
                val targetLocation = when {
                    prefs.manualLocation != null -> prefs.manualLocation
                    app.locationProvider.hasLocationPermission() ->
                        app.locationProvider.getCurrentDeviceLocation() ?: cached?.location
                    else -> cached?.location
                }

                if (targetLocation != null) {
                    app.counterTrackingMonitor.updateLocation(targetLocation)
                    app.lightningMonitor.updateLocation(targetLocation)
                }
                app.counterTrackingMonitor.updateTrackerRules(prefs.trackerRules)
                app.counterTrackingMonitor.ensureContinuousMonitoring(prefs.counterTrackingEnabled)
                app.lightningMonitor.ensureRunning(prefs.lightningEnabled)
                app.garminWatchBridge.setEnabled(prefs.garminBridgeEnabled, prefs.garminBridgePort)
                if (cached != null) {
                    app.garminWatchBridge.updatePayload(
                        snapshot = cached,
                        useImperial = prefs.useImperial,
                        suspectedTrackerCount = app.counterTrackingMonitor.state.value.suspectedCount
                    )
                }

                if (targetLocation != null) {
                    // Automatically maintain 100-mile offline terrain cache wherever user goes
                    launch {
                        runCatching {
                            app.terrainMapManager.ensureSectorCached(
                                location = targetLocation,
                                autoDownloadEnabled = prefs.autoDownloadOfflineMaps
                            )
                        }
                    }

                    val snapshotResult = runCatching {
                        app.repository.fetchLiveSnapshot(
                            location = targetLocation,
                            radiusKm = prefs.radiusKm,
                            minMagnitude = prefs.minMagnitude
                        )
                    }
                    snapshotResult.onSuccess { snapshot ->
                        val trackerHazards = app.counterTrackingMonitor.getCurrentSuspectedHazards()
                        val mergedHazards = (trackerHazards +
                            listOfNotNull(app.lightningMonitor.currentHazard()) + snapshot.hazards)
                            .distinctBy { it.id }
                            .sortedByDescending { it.threatValue }
                        val (sev, score) = ThreatAssessor.assessOverall(mergedHazards)
                        val mergedSnapshot = snapshot.copy(
                            hazards = mergedHazards,
                            domainSummaries = ThreatAssessor.buildDomainSummaries(
                                mergedHazards,
                                snapshot.conditions,
                                snapshot.agiProgress
                            ),
                            overallThreatLevel = sev,
                            threatScore = score
                        )

                        val latestPrefs = app.preferencesDataStore.preferencesFlow.first()
                        app.garminWatchBridge.setEnabled(latestPrefs.garminBridgeEnabled, latestPrefs.garminBridgePort)
                        app.garminWatchBridge.updatePayload(
                            snapshot = mergedSnapshot,
                            useImperial = latestPrefs.useImperial,
                            suspectedTrackerCount = app.counterTrackingMonitor.state.value.suspectedCount
                        )
                        VigilNotificationManager.updatePersistentNotification(
                            context = this@VigilMonitorService,
                            snapshot = mergedSnapshot,
                            syncIntervalMinutes = latestPrefs.syncIntervalMinutes
                        )
                        VigilNotificationManager.evaluateAndNotifyNewThreats(
                            context = this@VigilMonitorService,
                            snapshot = mergedSnapshot,
                            preferences = latestPrefs,
                            preferencesDataStore = app.preferencesDataStore
                        )
                    }
                }

                if (prefs.syncIntervalMinutes <= 0) {
                    // Request-only mode: wait indefinitely until user taps Sync Now.
                    refreshTrigger.receive()
                } else {
                    val intervalMs = prefs.syncIntervalMinutes * 60_000L
                    withTimeoutOrNull(intervalMs) {
                        refreshTrigger.receive()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        refreshTrigger.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.VIGIL_START_MONITOR"
        const val ACTION_REFRESH = "com.example.action.VIGIL_REFRESH_MONITOR"
        const val ACTION_STOP = "com.example.action.VIGIL_STOP_MONITOR"

        fun startOrUpdate(context: Context) {
            if (!VigilNotificationManager.hasNotificationPermission(context)) return
            val intent = Intent(context, VigilMonitorService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, VigilMonitorService::class.java)
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
