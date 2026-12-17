package com.example.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.example.domain.model.CounterTrackingState
import com.example.domain.model.DetectedTrackerSignal
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.LocationPoint
import com.example.domain.model.ThreatSeverity
import com.example.domain.model.TrackerRule
import com.example.domain.model.TrackerTrustStatus
import com.example.domain.util.GeoMath
import com.example.domain.util.ThreatAssessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class TrackerSignatureMatch(
    val vendorLabel: String,
    val signatureKey: String,
    val separatedFromOwner: Boolean
)

object TrackerCorrelationEngine {
    private val TILE_UUID = UUID.fromString("0000FEED-0000-1000-8000-00805F9B34FB")
    private val SMART_TAG_UUID_1 = UUID.fromString("0000FD5A-0000-1000-8000-00805F9B34FB")
    private val SMART_TAG_UUID_2 = UUID.fromString("0000FD59-0000-1000-8000-00805F9B34FB")
    private val FIND_MY_UUID = UUID.fromString("0000FD44-0000-1000-8000-00805F9B34FB")
    private val GOOGLE_FMD_UUID = UUID.fromString("0000FE2C-0000-1000-8000-00805F9B34FB")
    private val GOOGLE_FAST_PAIR_UUID = UUID.fromString("0000FEAA-0000-1000-8000-00805F9B34FB")

    fun resolveTrustStatus(
        trackerId: String,
        macAddress: String,
        rules: List<TrackerRule>
    ): TrackerTrustStatus {
        val rule = rules.firstOrNull {
            it.trackerId == trackerId || it.macAddress.equals(macAddress, ignoreCase = true)
        } ?: return TrackerTrustStatus.NEUTRAL
        return if (rule.isBlacklisted) TrackerTrustStatus.BLACKLISTED else TrackerTrustStatus.WHITELISTED
    }

    fun identifyTrackerAdvertisement(
        macAddress: String,
        serviceUuids: List<UUID>,
        appleManufacturerData: ByteArray?,
        deviceName: String?
    ): TrackerSignatureMatch? {
        if (appleManufacturerData != null && appleManufacturerData.size >= 2) {
            val typeByte = appleManufacturerData[0].toInt() and 0xFF
            if (typeByte == 0x12 || typeByte == 0x07) {
                val statusByte = appleManufacturerData.getOrNull(2)?.toInt()?.and(0xFF) ?: 0
                val separated = (statusByte and 0x20) != 0 || typeByte == 0x12
                val keyPrefix = appleManufacturerData.take(6).joinToString("") { "%02x".format(it) }
                return TrackerSignatureMatch(
                    vendorLabel = if (typeByte == 0x12) "Apple Find My / AirTag" else "Unfamiliar AirTag Beacon",
                    signatureKey = "apple_${macAddress}_$keyPrefix",
                    separatedFromOwner = separated
                )
            }
        }

        if (serviceUuids.contains(FIND_MY_UUID)) {
            return TrackerSignatureMatch("Apple Find My Accessory", "findmy_$macAddress", true)
        }
        if (serviceUuids.contains(TILE_UUID)) {
            return TrackerSignatureMatch("Tile Tracker", "tile_$macAddress", true)
        }
        if (serviceUuids.contains(SMART_TAG_UUID_1) || serviceUuids.contains(SMART_TAG_UUID_2)) {
            return TrackerSignatureMatch("Samsung SmartTag", "smarttag_$macAddress", true)
        }
        if (serviceUuids.contains(GOOGLE_FMD_UUID) || serviceUuids.contains(GOOGLE_FAST_PAIR_UUID)) {
            return TrackerSignatureMatch("Find My Device Tag", "gfmd_$macAddress", true)
        }
        val lowerName = deviceName.orEmpty().lowercase(Locale.US)
        if (lowerName.contains("airtag") || lowerName.contains("tile") ||
            lowerName.contains("smarttag") || lowerName.contains("chipolo") ||
            lowerName.contains("pebblebee")
        ) {
            return TrackerSignatureMatch("BLE Tracker ($deviceName)", "named_$macAddress", true)
        }
        return null
    }

    fun mergeSighting(
        existing: DetectedTrackerSignal?,
        match: TrackerSignatureMatch,
        macAddress: String,
        rssi: Int,
        location: LocationPoint?,
        nowMs: Long,
        rules: List<TrackerRule> = emptyList()
    ): DetectedTrackerSignal {
        val trust = resolveTrustStatus(match.signatureKey, macAddress, rules)

        if (existing == null) {
            val initialSuspected = trust == TrackerTrustStatus.BLACKLISTED
            val initialReason = when (trust) {
                TrackerTrustStatus.WHITELISTED -> "Whitelisted safe beacon (${rssi} dBm)"
                TrackerTrustStatus.BLACKLISTED -> "BLACKLISTED tracker spotted nearby (${rssi} dBm)"
                TrackerTrustStatus.NEUTRAL -> "Initial BLE sighting (${rssi} dBm)"
            }
            return DetectedTrackerSignal(
                id = match.signatureKey,
                vendorLabel = match.vendorLabel,
                macAddress = macAddress,
                rssi = rssi,
                firstSeenEpochMs = nowMs,
                lastSeenEpochMs = nowMs,
                sightingCount = 1,
                firstLat = location?.latitude,
                firstLon = location?.longitude,
                lastLat = location?.latitude,
                lastLon = location?.longitude,
                maxDistanceMovedKm = 0.0,
                separatedFromOwner = match.separatedFromOwner,
                isSuspectedTracking = initialSuspected,
                trustStatus = trust,
                reason = initialReason
            )
        }

        val movedKm = if (existing.firstLat != null && existing.firstLon != null && location != null) {
            maxOf(
                existing.maxDistanceMovedKm,
                GeoMath.haversineDistanceKm(
                    existing.firstLat,
                    existing.firstLon,
                    location.latitude,
                    location.longitude
                )
            )
        } else {
            existing.maxDistanceMovedKm
        }

        val updatedCount = existing.sightingCount + 1
        val durationMin = (nowMs - existing.firstSeenEpochMs) / 60_000.0
        val followedAcrossLocations = movedKm >= 0.35 && durationMin >= 3.0 && updatedCount >= 2
        val persistentSeparatedClose = existing.separatedFromOwner && durationMin >= 8.0 && rssi >= -74 && updatedCount >= 4

        val suspected = when (trust) {
            TrackerTrustStatus.WHITELISTED -> false
            TrackerTrustStatus.BLACKLISTED -> true
            TrackerTrustStatus.NEUTRAL ->
                (existing.trustStatus != TrackerTrustStatus.WHITELISTED && existing.isSuspectedTracking) ||
                    followedAcrossLocations ||
                    persistentSeparatedClose
        }

        val reason = when {
            trust == TrackerTrustStatus.WHITELISTED -> "Whitelisted safe beacon (${rssi} dBm)"
            trust == TrackerTrustStatus.BLACKLISTED -> String.format(
                Locale.US,
                "BLACKLISTED tracker in range (%d sightings, RSSI %d dBm)",
                updatedCount,
                rssi
            )
            followedAcrossLocations -> String.format(
                Locale.US,
                "Followed %.2f km over %.0f min (%d hits)",
                movedKm,
                durationMin,
                updatedCount
            )
            persistentSeparatedClose -> String.format(
                Locale.US,
                "Lingering separated tag for %.0f min (%d dBm)",
                durationMin,
                rssi
            )
            else -> String.format(
                Locale.US,
                "Observed %d times over %.0f min (%d dBm)",
                updatedCount,
                durationMin.coerceAtLeast(0.0),
                rssi
            )
        }

        return existing.copy(
            rssi = rssi,
            lastSeenEpochMs = nowMs,
            sightingCount = updatedCount,
            lastLat = location?.latitude ?: existing.lastLat,
            lastLon = location?.longitude ?: existing.lastLon,
            maxDistanceMovedKm = movedKm,
            separatedFromOwner = existing.separatedFromOwner || match.separatedFromOwner,
            isSuspectedTracking = suspected,
            trustStatus = trust,
            reason = reason
        )
    }

    fun applyTrustRuleToExisting(
        existing: DetectedTrackerSignal,
        rules: List<TrackerRule>
    ): DetectedTrackerSignal {
        val trust = resolveTrustStatus(existing.id, existing.macAddress, rules)
        val durationMin = (existing.lastSeenEpochMs - existing.firstSeenEpochMs) / 60_000.0
        val correlationMatch = (existing.maxDistanceMovedKm >= 0.35 && durationMin >= 3.0 && existing.sightingCount >= 2) ||
            (existing.separatedFromOwner && durationMin >= 8.0 && existing.rssi >= -74 && existing.sightingCount >= 4)

        val suspected = when (trust) {
            TrackerTrustStatus.WHITELISTED -> false
            TrackerTrustStatus.BLACKLISTED -> true
            TrackerTrustStatus.NEUTRAL -> correlationMatch
        }
        val reason = when (trust) {
            TrackerTrustStatus.WHITELISTED -> "Whitelisted safe beacon"
            TrackerTrustStatus.BLACKLISTED -> "BLACKLISTED tracker (${existing.rssi} dBm)"
            TrackerTrustStatus.NEUTRAL -> existing.reason
        }
        return existing.copy(
            trustStatus = trust,
            isSuspectedTracking = suspected,
            reason = reason
        )
    }

    fun toHazardEvent(tracker: DetectedTrackerSignal): HazardEvent {
        val isBlacklisted = tracker.trustStatus == TrackerTrustStatus.BLACKLISTED
        val base = HazardEvent(
            id = "tracker_${tracker.id}",
            title = if (isBlacklisted) {
                "Blacklisted Tracker: ${tracker.vendorLabel}"
            } else {
                "Suspected Tracking: ${tracker.vendorLabel}"
            },
            headline = tracker.reason,
            description = "Unfamiliar BLE tracking beacon (${tracker.macAddress}) detected near your position. " +
                "First observed ${((tracker.lastSeenEpochMs - tracker.firstSeenEpochMs) / 60_000L).coerceAtLeast(1)} min ago; " +
                "moved ${String.format(Locale.US, "%.2f", tracker.maxDistanceMovedKm)} km with you.",
            instruction = "Inspect bags, pockets, vehicle wheel wells, and undercarriage in a well-lit public location. Whitelist if it belongs to you or companion, or Blacklist to keep high-alert watch.",
            category = HazardCategory.COUNTER_TRACKING,
            severity = if (isBlacklisted || tracker.maxDistanceMovedKm >= 0.35) ThreatSeverity.CRITICAL else ThreatSeverity.HIGH,
            sourceName = "Vigil Counter-Track BLE",
            sourceUrl = null,
            latitude = tracker.lastLat,
            longitude = tracker.lastLon,
            distanceKm = 0.0,
            bearingDegrees = null,
            magnitudeOrMetric = "${tracker.rssi} dBm",
            issuedAtEpochMs = tracker.lastSeenEpochMs,
            expiresAtEpochMs = null
        )
        return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
    }
}

class CounterTrackingMonitor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val sightingsMap = LinkedHashMap<String, DetectedTrackerSignal>()
    private val alertedTrackerIds = mutableSetOf<String>()

    @Volatile
    private var currentLocation: LocationPoint? = null
    @Volatile
    private var activeRules: List<TrackerRule> = emptyList()
    @Volatile
    private var monitoringEnabled: Boolean = true

    private var continuousLoopJob: Job? = null
    private var activeSweepJob: Job? = null
    private var onSuspectedTrackerCallback: ((HazardEvent) -> Unit)? = null

    private val _state = MutableStateFlow(
        CounterTrackingState(
            hasBluetoothPermission = hasBluetoothScanPermission(context),
            isBluetoothAdapterOn = bluetoothManager?.adapter?.isEnabled == true
        )
    )
    val state: StateFlow<CounterTrackingState> = _state.asStateFlow()

    fun setOnSuspectedTrackerListener(listener: (HazardEvent) -> Unit) {
        onSuspectedTrackerCallback = listener
    }

    fun updateLocation(location: LocationPoint?) {
        currentLocation = location
    }

    fun updateTrackerRules(rules: List<TrackerRule>) {
        activeRules = rules
        val newlyAlerted = mutableListOf<DetectedTrackerSignal>()
        synchronized(sightingsMap) {
            val keys = sightingsMap.keys.toList()
            for (k in keys) {
                val old = sightingsMap[k] ?: continue
                val updated = TrackerCorrelationEngine.applyTrustRuleToExisting(old, rules)
                sightingsMap[k] = updated
                if (!updated.isSuspectedTracking || updated.trustStatus == TrackerTrustStatus.WHITELISTED) {
                    alertedTrackerIds.remove(updated.id)
                } else if (updated.isSuspectedTracking && alertedTrackerIds.add(updated.id)) {
                    newlyAlerted += updated
                }
            }
        }
        publishStateSnapshot()
        newlyAlerted.forEach {
            onSuspectedTrackerCallback?.invoke(TrackerCorrelationEngine.toHazardEvent(it))
        }
    }

    fun hasBluetoothScanPermission(ctx: Context = context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun ensureContinuousMonitoring(enabled: Boolean) {
        monitoringEnabled = enabled
        if (!enabled) {
            continuousLoopJob?.cancel()
            continuousLoopJob = null
            activeSweepJob?.cancel()
            activeSweepJob = null
            publishStateSnapshot(isScanning = false)
            return
        }
        if (continuousLoopJob?.isActive == true) return
        continuousLoopJob = scope.launch {
            while (isActive && monitoringEnabled) {
                runSingleSweep()
                delay(35_000L)
            }
        }
    }

    fun triggerScanSweep(enabled: Boolean) {
        ensureContinuousMonitoring(enabled)
        if (enabled && activeSweepJob?.isActive != true) {
            activeSweepJob = scope.launch {
                runSingleSweep()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runSingleSweep() {
        val hasPerm = hasBluetoothScanPermission(context)
        val adapter = bluetoothManager?.adapter
        val adapterOn = adapter?.isEnabled == true

        if (!monitoringEnabled || !hasPerm || !adapterOn) {
            publishStateSnapshot(isScanning = false)
            return
        }
        val scanner: BluetoothLeScanner = adapter?.bluetoothLeScanner ?: run {
            publishStateSnapshot(isScanning = false)
            return
        }

        _state.update {
            it.copy(
                isEnabled = true,
                hasBluetoothPermission = true,
                isBluetoothAdapterOn = true,
                isScanning = true,
                statusNote = "Background BLE counter-tracking active"
            )
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleScanResult(result)
            }

            override fun onBatchScanResults(results: List<ScanResult>) {
                results.forEach { handleScanResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                _state.update {
                    it.copy(isScanning = false, statusNote = "BLE scan error ($errorCode)")
                }
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .build()

        val started = runCatching {
            scanner.startScan(null, settings, callback)
            true
        }.getOrDefault(false)

        if (!started) {
            publishStateSnapshot(isScanning = false)
            return
        }

        try {
            delay(10_000L)
        } finally {
            runCatching { scanner.stopScan(callback) }
        }

        val now = System.currentTimeMillis()
        synchronized(sightingsMap) {
            sightingsMap.entries.removeIf { (_, s) ->
                !s.isSuspectedTracking && (now - s.lastSeenEpochMs) > 6 * 3_600_000L
            }
        }
        publishStateSnapshot(isScanning = false, scannedAtMs = now)
    }

    private fun publishStateSnapshot(
        isScanning: Boolean = _state.value.isScanning,
        scannedAtMs: Long? = _state.value.lastScanEpochMs
    ) {
        val hasPerm = hasBluetoothScanPermission(context)
        val adapterOn = bluetoothManager?.adapter?.isEnabled == true
        val trackerList = synchronized(sightingsMap) {
            sightingsMap.values.sortedWith(
                compareByDescending<DetectedTrackerSignal> { it.isSuspectedTracking }
                    .thenByDescending { it.trustStatus == TrackerTrustStatus.BLACKLISTED }
                    .thenByDescending { it.lastSeenEpochMs }
            )
        }
        val surfacedSuspected = trackerList.count {
            it.isSuspectedTracking && it.trustStatus != TrackerTrustStatus.WHITELISTED
        }
        _state.update {
            it.copy(
                isEnabled = monitoringEnabled,
                isScanning = isScanning,
                hasBluetoothPermission = hasPerm,
                isBluetoothAdapterOn = adapterOn,
                trackers = trackerList,
                suspectedCount = surfacedSuspected,
                lastScanEpochMs = scannedAtMs,
                statusNote = when {
                    !monitoringEnabled -> "Counter-tracking paused"
                    !hasPerm -> "Grant Bluetooth scan permission in Settings"
                    !adapterOn -> "Bluetooth off • Turn on for continuous watch"
                    surfacedSuspected > 0 -> "ALERT: $surfacedSuspected possible tracking device(s) detected"
                    else -> "Continuous background watch active • Clear"
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val record = result.scanRecord ?: return
        val uuids = record.serviceUuids?.mapNotNull(ParcelUuid::getUuid).orEmpty()
        val appleBytes = record.getManufacturerSpecificData(0x004C)
        val deviceName = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                record.deviceName
            } else {
                result.device?.name ?: record.deviceName
            }
        }.getOrNull()

        val mac = result.device?.address ?: return
        val match = TrackerCorrelationEngine.identifyTrackerAdvertisement(
            macAddress = mac,
            serviceUuids = uuids,
            appleManufacturerData = appleBytes,
            deviceName = deviceName
        ) ?: return

        val now = System.currentTimeMillis()
        val merged = synchronized(sightingsMap) {
            val existing = sightingsMap[match.signatureKey]
            val updated = TrackerCorrelationEngine.mergeSighting(
                existing = existing,
                match = match,
                macAddress = mac,
                rssi = result.rssi,
                location = currentLocation,
                nowMs = now,
                rules = activeRules
            )
            sightingsMap[match.signatureKey] = updated
            updated
        }

        if (merged.isSuspectedTracking &&
            merged.trustStatus != TrackerTrustStatus.WHITELISTED &&
            alertedTrackerIds.add(merged.id)
        ) {
            publishStateSnapshot()
            onSuspectedTrackerCallback?.invoke(TrackerCorrelationEngine.toHazardEvent(merged))
        }
    }

    fun getCurrentSuspectedHazards(): List<HazardEvent> {
        return synchronized(sightingsMap) {
            sightingsMap.values
                .filter { it.isSuspectedTracking && it.trustStatus != TrackerTrustStatus.WHITELISTED }
                .map { TrackerCorrelationEngine.toHazardEvent(it) }
        }
    }

    fun clearSightings() {
        synchronized(sightingsMap) {
            sightingsMap.clear()
            alertedTrackerIds.clear()
        }
        publishStateSnapshot()
    }
}
